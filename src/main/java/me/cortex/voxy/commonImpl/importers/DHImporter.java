package me.cortex.voxy.commonImpl.importers;

import me.cortex.voxy.client.core.util.ExpansionUtil;
import me.cortex.voxy.common.Logger;
import me.cortex.voxy.common.thread.Service;
import me.cortex.voxy.common.thread.ServiceManager;
import me.cortex.voxy.common.util.ByteBufferBackedInputStream;
import me.cortex.voxy.common.util.Pair;
import me.cortex.voxy.common.voxelization.VoxelizedSection;
import me.cortex.voxy.common.voxelization.WorldConversionFactory;
import me.cortex.voxy.common.voxelization.WorldVoxilizedSectionMipper;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldUpdater;
import me.cortex.voxy.common.world.other.Mapper;
import me.cortex.voxy.commonImpl.importers.IDataImporter.ICompletionCallback;
import me.cortex.voxy.commonImpl.importers.IDataImporter.IUpdateCallback;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.io.IOUtils;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.zstd.Zstd;
import org.tukaani.xz.BasicArrayCache;
import org.tukaani.xz.ResettableArrayCache;
import org.tukaani.xz.XZInputStream;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

public class DHImporter implements IDataImporter {
    private final Connection db;
    private final WorldEngine engine;
    private final Service service;
    private final Level world;
    private final int bottomOfWorld;
    private final int worldHeightSections;
    private final Holder.Reference<Biome> defaultBiome;
    private final Registry<Biome> biomeRegistry;
    private final Registry<Block> blockRegistry;
    private Thread runner;
    private volatile boolean isRunning = false;
    private final AtomicInteger processedChunks = new AtomicInteger();
    private int totalChunks;
    private IUpdateCallback updateCallback;

    private record Task(int x, int z, int fmt, int compression) {
        public long distanceFromZero() {
            return ((long)this.x)*this.x+((long)this.z)*this.z;
        }
    }
    private final ConcurrentLinkedDeque<Task> tasks = new ConcurrentLinkedDeque<>();

    private static int readVarint(DataInputStream in) throws IOException {
        int value = 0;
        int shift = 0;
        byte b;
        do {
            if (shift >= 32) throw new IOException("invalid varint");
            b = in.readByte();
            value |= (b & 127) << shift;
            shift += 7;
        } while ((b & 128) != 0);
        return value;
    }

    private static int zigzagDecode(int n) {
        return (n >>> 1) ^ -(n & 1);
    }

    private static final class ColumnData {
        int[] counts = new int[64 * 64];
        int[] offsets = new int[64 * 64];
        int[] ids = new int[8192];
        int[] heights = new int[8192];
        int[] bottomYs = new int[8192];
        byte[] skyLights = new byte[8192];
        byte[] blockLights = new byte[8192];
        int totalDataPoints;

        void ensureCapacity(int requiredCapacity) {
            var grown = DhColumnDataCapacity.ensureCapacity(
                    new DhColumnDataCapacity.DataArrays(this.ids, this.heights, this.bottomYs, this.skyLights, this.blockLights),
                    requiredCapacity
            );
            this.ids = grown.ids();
            this.heights = grown.heights();
            this.bottomYs = grown.bottomYs();
            this.skyLights = grown.skyLights();
            this.blockLights = grown.blockLights();
        }
    }

    private static final class WorkCTX {
        private final PreparedStatement stmt;
        private final PreparedStatement stmtV2;
        private final ResettableArrayCache cache;
        private final long[] storageCache;
        private final byte[] colScratch;
        private final VoxelizedSection section;

        private ByteBuffer zstdScratch;
        private ByteBuffer zstdScratch2;
        private final long zstdDCtx;
        final ColumnData columnData = new ColumnData();

        public WorkCTX(PreparedStatement stmt, PreparedStatement stmtV2, int worldHeight) {
            this.stmt = stmt;
            this.stmtV2 = stmtV2;
            this.cache = new ResettableArrayCache(new BasicArrayCache());
            this.storageCache = new long[64*16*worldHeight];
            this.colScratch = new byte[1<<16];
            this.section = VoxelizedSection.createEmpty();
            this.zstdDCtx = Zstd.ZSTD_createDCtx();
        }

        public void free() {
            if (this.zstdScratch != null) {
                MemoryUtil.memFree(this.zstdScratch);
                MemoryUtil.memFree(this.zstdScratch2);
                Zstd.ZSTD_freeDCtx(this.zstdDCtx);
            }
        }
    }

    public DHImporter(File file, WorldEngine worldEngine, Level mcWorld, ServiceManager servicePool, BooleanSupplier rateLimiter) {
        this.engine = worldEngine;
        this.world = mcWorld;
        this.biomeRegistry = mcWorld.registryAccess().registryOrThrow(Registries.BIOME);
        this.defaultBiome = this.biomeRegistry.getHolder(Biomes.PLAINS).orElseThrow();
        this.blockRegistry = mcWorld.registryAccess().registryOrThrow(Registries.BLOCK);

        this.bottomOfWorld = mcWorld.getMinBuildHeight();
        int worldHeight = mcWorld.getHeight();
        this.worldHeightSections = (worldHeight+15)/16;

        String con = "jdbc:sqlite:" + file.getPath();
        try {
            this.db = DriverManager.getConnection(con);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        this.service = servicePool.createService(()->{
            try {
                var dataFetchStmt = this.db.prepareStatement("SELECT Data,ColumnGenerationStep,Mapping FROM FullData WHERE DetailLevel = 0 AND PosX = ? AND PosZ = ?;");
                var dataFetchStmtV2 = this.db.prepareStatement("SELECT Data,NorthAdjData,SouthAdjData,EastAdjData,WestAdjData,ColumnGenerationStep,Mapping FROM FullData WHERE DetailLevel = 0 AND PosX = ? AND PosZ = ?;");
                var ctx = new WorkCTX(dataFetchStmt, dataFetchStmtV2, this.worldHeightSections*16);
                return new Pair<>(()->{
                    this.importSection(ctx, this.tasks.poll());
                },()->{
                    ctx.free();
                    try {
                        dataFetchStmt.close();
                        dataFetchStmtV2.close();
                    } catch (SQLException e) {
                        throw new RuntimeException(e);
                    }
                });
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }
        }, 10, "DH Importer", rateLimiter);
    }

    public void runImport(IUpdateCallback updateCallback, ICompletionCallback completionCallback) {
        if (this.isRunning()) {
            throw new IllegalStateException();
        }
        this.engine.acquireRef();
        this.updateCallback = updateCallback;
        this.runner = new Thread(()-> {
            Queue<Task> taskQ = new PriorityQueue<>(Comparator.comparingLong(Task::distanceFromZero));
            try (var stmt = this.db.createStatement()) {
                var resSet = stmt.executeQuery("SELECT PosX,PosZ,CompressionMode,DataFormatVersion FROM FullData WHERE DetailLevel = 0;");
                while (resSet.next()) {
                    int x = resSet.getInt(1);
                    int z = resSet.getInt(2);
                    int compression = resSet.getInt(3);
                    int format = resSet.getInt(4);
                    if (format != 1 && format != 2) {
                        Logger.warn("Unknown format mode: " + format);
                        continue;
                    }
                    if (compression != 3 && compression != 4) {
                        Logger.warn("Unknown compression mode: " + compression);
                        continue;
                    }
                    taskQ.add(new Task(x, z, format, compression));
                }
                resSet.close();

            } catch (SQLException e) {
                throw new RuntimeException(e);
            }

            this.totalChunks = taskQ.size() * (4*4);//(since there are 4*4 chunks to every dh section)

            while (this.isRunning&&!taskQ.isEmpty()) {
                this.tasks.add(taskQ.poll());
                this.service.execute();

                while (this.tasks.size() > 100 && this.isRunning) {
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            while (!this.tasks.isEmpty()) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }

            completionCallback.onCompletion(this.processedChunks.get());
            this.shutdown();
        });
        this.isRunning = true;
        this.runner.setDaemon(true);
        this.runner.start();
    }

    private static String getSerialBlockState(BlockState state) {
        var props = new ArrayList<>(state.getProperties());
        props.sort((a, b) -> a.getName().compareTo(b.getName()));
        StringBuilder b = new StringBuilder();
        for (var prop : props) {
            String val = "NULL";
            if (state.hasProperty(prop)) {
                val = state.getValue(prop).toString();
            }
            b.append("{").append(prop.getName()).append(":").append(val).append("}");
        }
        return b.toString();
    }

    //TODO: add global mapping cache (with thread local secondary cache)
    private long[] readMappings(InputStream in, WorkCTX ctx) throws IOException {
        final String BLOCK_STATE_SEPARATOR_STRING = "_DH-BSW_";
        final String STATE_STRING_SEPARATOR = "_STATE_";
        var stream = new DataInputStream(in);
        int entries = stream.readInt();
        if (entries < 0)
            throw new IllegalStateException();
        long[] out = new long[entries];
        for (int i = 0; i < entries; i++) {
            int biomeId;
            int blockId;
            String encEntry = stream.readUTF();
            int idx = encEntry.indexOf(BLOCK_STATE_SEPARATOR_STRING);
            if (idx == -1)
                throw new IllegalStateException();
            {
                var biomeRes = ResourceLocation.tryParse(encEntry.substring(0, idx));
                var biome = this.biomeRegistry.getOptional(biomeRes).orElse(this.defaultBiome.value());
                biomeId = this.engine.getMapper().getIdForBiome(this.biomeRegistry.wrapAsHolder(biome));
            }
            {
                int b = idx + BLOCK_STATE_SEPARATOR_STRING.length();
                if (encEntry.substring(b).equals("AIR")) {
                    blockId = 0;
                } else {
                    var sIdx = encEntry.indexOf(STATE_STRING_SEPARATOR, b);
                    String bStateStr = null;
                    if (sIdx != -1) {
                        bStateStr = encEntry.substring(sIdx + STATE_STRING_SEPARATOR.length());
                    }
                    var bId = ResourceLocation.tryParse(encEntry.substring(b, sIdx != -1 ? sIdx : encEntry.length()));
                    var maybeBlock = this.blockRegistry.getOptional(bId);
                    Block block = Blocks.AIR;
                    if (maybeBlock.isPresent()) {
                        block = maybeBlock.get();
                    }
                    var state = block.defaultBlockState();
                    if (bStateStr != null && block != Blocks.AIR) {
                        boolean found = false;
                        for (BlockState bState : block.getStateDefinition().getPossibleStates()) {
                            if (getSerialBlockState(bState).equals(bStateStr)) {
                                state = bState;
                                found = true;
                                break;
                            }
                        }
                        if (!found) {
                            Logger.warn("Could not find block state with data", encEntry.substring(b));
                        }
                    }
                    if (block  == Blocks.AIR) {
                        Logger.warn("Could not find block entry with id:", bId);
                    }
                    blockId = this.engine.getMapper().getIdForBlockState(state);
                }
            }
            out[i] = Mapper.composeMappingId((byte) 0, blockId, biomeId);
        }
        stream.close();
        return out;
    }

    private static int getId(long dp) {
        return (int)(dp&Integer.MAX_VALUE);
    }

    private static int getHeight(long dp) {
        return (int)((dp>>>32)&((1<<12)-1));
    }

    private static int getMinHeight(long dp) {
        return (int)((dp>>>(32+12))&((1<<12)-1));
    }

    private static int getSkyLight(long dp) {
        return (int)((dp>>>(32+12+12))&0xF);
    }

    private static int getBlockLight(long dp) {
        return (int)((dp>>>(32+12+12+4))&0xF);
    }

    private static InputStream createDecompressedStream(int decompressor, InputStream in, WorkCTX ctx) throws IOException {
        if (decompressor == 3) {
            ctx.cache.reset();
            return new XZInputStream(IOUtils.toBufferedInputStream(in), -1, false, ctx.cache);
        } else if (decompressor == 4) {
            byte[] compressed = DhStreamReader.readAllBytes(in, 65536);
            if (ctx.zstdScratch == null || ctx.zstdScratch.capacity() < compressed.length) {
                if (ctx.zstdScratch != null) {
                    MemoryUtil.memFree(ctx.zstdScratch);
                }
                ctx.zstdScratch = MemoryUtil.memAlloc(Math.max(65536, compressed.length));
            }
            if (ctx.zstdScratch2 == null) {
                ctx.zstdScratch2 = MemoryUtil.memAlloc(262144);
            }
            ctx.zstdScratch.clear();
            ctx.zstdScratch.put(compressed);
            ctx.zstdScratch.limit(compressed.length).rewind();
            ctx.zstdScratch2.clear();
            var baos = new java.io.ByteArrayOutputStream();
            long srcPos = 0;
            long srcSize = ctx.zstdScratch.remaining();
            while (srcPos < srcSize) {
                ctx.zstdScratch.position((int)srcPos);
                long contentSize = Zstd.ZSTD_getFrameContentSize(ctx.zstdScratch);
                if (contentSize == Zstd.ZSTD_CONTENTSIZE_ERROR || contentSize == Zstd.ZSTD_CONTENTSIZE_UNKNOWN) {
                    long estimated = Math.min(srcSize - srcPos, 1024L * 1024) * 10;
                    if ((int)estimated > ctx.zstdScratch2.capacity()) {
                        MemoryUtil.memFree(ctx.zstdScratch2);
                        ctx.zstdScratch2 = MemoryUtil.memAlloc((int)estimated);
                    }
                    contentSize = ctx.zstdScratch2.capacity();
                }
                if ((int)contentSize > ctx.zstdScratch2.capacity()) {
                    MemoryUtil.memFree(ctx.zstdScratch2);
                    ctx.zstdScratch2 = MemoryUtil.memAlloc((int)(contentSize * 1.1));
                }
                ctx.zstdScratch2.clear();
                long decompResult = Zstd.nZSTD_decompressDCtx(ctx.zstdDCtx,
                    MemoryUtil.memAddress(ctx.zstdScratch2), ctx.zstdScratch2.capacity(),
                    MemoryUtil.memAddress(ctx.zstdScratch) + srcPos, srcSize - srcPos);
                if (Zstd.ZSTD_isError(decompResult)) {
                    throw new IllegalStateException("ZSTD EXCEPTION: " + Zstd.ZSTD_getErrorName(decompResult));
                }
                byte[] arr = new byte[(int)decompResult];
                ctx.zstdScratch2.get(arr);
                baos.write(arr);
                srcPos += Zstd.nZSTD_findFrameCompressedSize(MemoryUtil.memAddress(ctx.zstdScratch) + srcPos, srcSize - srcPos);
                ctx.zstdScratch2.clear();
            }
            return new java.io.ByteArrayInputStream(baos.toByteArray());
        } else {
            throw new IllegalArgumentException("Unknown compressor " + decompressor);
        }
    }

    private void readColumnDataV1(int X, int Z, InputStream in, WorkCTX ctx, long[] mapping) throws IOException {
        var stream = new DataInputStream(in);
        long[] storage = ctx.storageCache;
        VoxelizedSection section = ctx.section;
        byte[] col = ctx.colScratch;
        for (int x = 0; x < 64; x++) {
            for (int z = 0; z < 64; z++) {
                int bPos = ExpansionUtil.expand(x&0xF, 0b00_00_0000_0000_1111) |
                           ExpansionUtil.expand(z, 0b00_11_0000_1111_0000);
                short cl = stream.readShort();
                if (cl < 0) {
                    throw new IllegalStateException();
                }
                stream.read(col, 0, cl*8);
                for (int j = 0; j < cl; j++) {
                    long entry = (long) LONG.get(col, j*8);
                    long mEntry = Mapper.withLight(mapping[getId(entry)], (getBlockLight(entry) << 4) | getSkyLight(entry));
                    int startY = getMinHeight(entry);
                    int tall = getHeight(entry);
                    int endY = Math.min(startY+tall, this.worldHeightSections*16);
                    startY = ExpansionUtil.expand(startY, 0b11111111_00_1111_0000_0000);
                    endY = ExpansionUtil.expand(endY, 0b11111111_00_1111_0000_0000);
                    final int Msk = 0b11111111_00_1111_0000_0000;
                    final int iMsk1 = (~Msk)+1;
                    for (int y = startY; y != endY; y = (y+iMsk1)&Msk) {
                        storage[y+bPos] = mEntry;
                    }
                }
            }

            if ((x+1)%16==0) {
                for (int sz = 0; sz < 4; sz++) {
                    for (int sy = 0; sy < this.worldHeightSections; sy++) {
                        {
                            int base = (sz|(sy<<2))<<12;
                            int nonAirCount = 0;
                            final var dat = section.section;
                            for (int i = 0; i < 4096; i++) {
                                nonAirCount += Mapper.isAir(dat[i] = storage[i+base])?0:1;
                            }
                            section.lvl0NonAirCount = nonAirCount;
                        }

                        WorldVoxilizedSectionMipper.mipSection(section, this.engine.getMapper());

                        section.setPosition(X*4+(x>>4), sy+(this.bottomOfWorld>>4), (Z*4)+sz);
                        WorldUpdater.insertUpdate(this.engine, section);
                    }

                    int count = this.processedChunks.incrementAndGet();
                    this.updateCallback.onUpdate(count, this.totalChunks);
                }
                Arrays.fill(storage, 0);
            }
        }
        stream.close();
    }

    private void readColumnDataV2(int X, int Z, InputStream mainIn, InputStream northIn, InputStream southIn, InputStream eastIn, InputStream westIn, WorkCTX ctx, long[] mapping) throws IOException {
        ColumnData cd = ctx.columnData;
        Arrays.fill(cd.counts, 0);
        cd.totalDataPoints = 0;

        readV2DataBlob(mainIn, cd, 1, 63, 1, 63);
        if (northIn != null) readV2DataBlob(northIn, cd, 0, 64, 0, 1);
        if (southIn != null) readV2DataBlob(southIn, cd, 0, 64, 63, 64);
        if (eastIn != null) readV2DataBlob(eastIn, cd, 63, 64, 0, 64);
        if (westIn != null) readV2DataBlob(westIn, cd, 0, 1, 0, 64);

        long[] storage = ctx.storageCache;
        VoxelizedSection section = ctx.section;
        for (int x = 0; x < 64; x++) {
            for (int z = 0; z < 64; z++) {
                int bPos = ExpansionUtil.expand(x&0xF, 0b00_00_0000_0000_1111) |
                           ExpansionUtil.expand(z, 0b00_11_0000_1111_0000);
                int idx = x * 64 + z;
                int count = cd.counts[idx];
                int offset = cd.offsets[idx];
                for (int j = 0; j < count; j++) {
                    int dpIdx = offset + j;
                    int id = cd.ids[dpIdx];
                    if (id < 0 || id >= mapping.length) {
                        Logger.warn("Invalid mapping ID " + id + " at x=" + x + " z=" + z + " j=" + j + " mappingSize=" + mapping.length);
                        continue;
                    }
                    long mEntry = Mapper.withLight(mapping[id], (cd.blockLights[dpIdx] << 4) | cd.skyLights[dpIdx]);
                    int startY = cd.bottomYs[dpIdx];
                    int tall = cd.heights[dpIdx];
                    int endY = Math.min(startY+tall, this.worldHeightSections*16);
                    startY = ExpansionUtil.expand(startY, 0b11111111_00_1111_0000_0000);
                    endY = ExpansionUtil.expand(endY, 0b11111111_00_1111_0000_0000);
                    final int Msk = 0b11111111_00_1111_0000_0000;
                    final int iMsk1 = (~Msk)+1;
                    for (int y = startY; y != endY; y = (y+iMsk1)&Msk) {
                        storage[y+bPos] = mEntry;
                    }
                }
            }

            if ((x+1)%16==0) {
                for (int sz = 0; sz < 4; sz++) {
                    for (int sy = 0; sy < this.worldHeightSections; sy++) {
                        {
                            int secBase = (sz|(sy<<2))<<12;
                            int nonAirCount = 0;
                            final var dat = section.section;
                            for (int i = 0; i < 4096; i++) {
                                nonAirCount += Mapper.isAir(dat[i] = storage[i+secBase])?0:1;
                            }
                            section.lvl0NonAirCount = nonAirCount;
                        }

                        WorldVoxilizedSectionMipper.mipSection(section, this.engine.getMapper());

                        section.setPosition(X*4+(x>>4), sy+(this.bottomOfWorld>>4), (Z*4)+sz);
                        WorldUpdater.insertUpdate(this.engine, section);
                    }

                    int count = this.processedChunks.incrementAndGet();
                    this.updateCallback.onUpdate(count, this.totalChunks);
                }
                Arrays.fill(storage, 0);
            }
        }
    }

    private void readV2DataBlob(InputStream in, ColumnData cd, int minX, int maxX, int minZ, int maxZ) throws IOException {
        var stream = new DataInputStream(in);
        try {
            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    int idx = x * 64 + z;
                    cd.counts[idx] = readVarint(stream);
                }
            }

            cd.totalDataPoints = DhV2ColumnLayout.assignOffsets(cd.counts, cd.offsets, minX, maxX, minZ, maxZ, cd.totalDataPoints);
            cd.ensureCapacity(cd.totalDataPoints);

            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    int idx = x * 64 + z;
                    int count = cd.counts[idx];
                    int offset = cd.offsets[idx];
                    for (int i = 0; i < count; i++) {
                        int dpIdx = offset + i;
                        int encodedId = readVarint(stream);
                        // V2 stores the mapping id here plus 2 presence flags:
                        // bit 0 -> bottomY delta/error stream has an entry
                        // bit 1 -> packed light stream has an entry
                        cd.ids[dpIdx] = encodedId >> 2;
                        cd.bottomYs[dpIdx] = encodedId & 1;
                        cd.blockLights[dpIdx] = (byte)((encodedId & 2) != 0 ? 1 : 0);
                        cd.skyLights[dpIdx] = 0;
                        cd.heights[dpIdx] = 0;
                    }
                }
            }

            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    int idx = x * 64 + z;
                    int count = cd.counts[idx];
                    int offset = cd.offsets[idx];
                    for (int i = 0; i < count; i++) {
                        cd.heights[offset + i] = readVarint(stream);
                    }
                }
            }

            int previousBottomY = 0;
            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    int idx = x * 64 + z;
                    int count = cd.counts[idx];
                    int offset = cd.offsets[idx];
                    for (int i = 0; i < count; i++) {
                        int dpIdx = offset + i;
                        int error = 0;
                        if (cd.bottomYs[dpIdx] != 0) {
                            error = zigzagDecode(readVarint(stream));
                        }
                        int bottomY = previousBottomY - cd.heights[dpIdx] + error;
                        cd.bottomYs[dpIdx] = bottomY;
                        previousBottomY = bottomY;
                    }
                }
            }

            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    int idx = x * 64 + z;
                    int count = cd.counts[idx];
                    int offset = cd.offsets[idx];
                    for (int i = 0; i < count; i++) {
                        int dpIdx = offset + i;
                        if (cd.blockLights[dpIdx] != 0) {
                            byte packedLight = stream.readByte();
                            cd.skyLights[dpIdx] = (byte)(packedLight & 0xF);
                            cd.blockLights[dpIdx] = (byte)((packedLight >> 4) & 0xF);
                        } else {
                            cd.skyLights[dpIdx] = 0;
                            cd.blockLights[dpIdx] = 0;
                        }
                    }
                }
            }

        } finally {
            stream.close();
        }
    }

    private void importSection(WorkCTX ctx, Task task) {
        if (!this.isRunning) {
            return;
        }
        try {
            if (task.fmt == 2) {
                ctx.stmtV2.setInt(1, task.x);
                ctx.stmtV2.setInt(2, task.z);
                try (var rs = ctx.stmtV2.executeQuery()) {
                    if (!rs.next()) return;
                    var mapping = readMappings(createDecompressedStream(task.compression, rs.getBinaryStream(7), ctx), ctx);
                    InputStream mainData = createDecompressedStream(task.compression, rs.getBinaryStream(1), ctx);
                    InputStream northStream = rs.getBinaryStream(2);
                    InputStream southStream = rs.getBinaryStream(3);
                    InputStream eastStream = rs.getBinaryStream(4);
                    InputStream westStream = rs.getBinaryStream(5);
                    InputStream northData = northStream != null ? createDecompressedStream(task.compression, northStream, ctx) : null;
                    InputStream southData = southStream != null ? createDecompressedStream(task.compression, southStream, ctx) : null;
                    InputStream eastData = eastStream != null ? createDecompressedStream(task.compression, eastStream, ctx) : null;
                    InputStream westData = westStream != null ? createDecompressedStream(task.compression, westStream, ctx) : null;
                    readColumnDataV2(task.x, task.z, mainData, northData, southData, eastData, westData, ctx, mapping);
                }
            } else {
                ctx.stmt.setInt(1, task.x);
                ctx.stmt.setInt(2, task.z);
                try (var rs = ctx.stmt.executeQuery()) {
                    if (!rs.next()) return;
                    var mapping = readMappings(createDecompressedStream(task.compression, rs.getBinaryStream(3), ctx), ctx);
                    readColumnDataV1(task.x, task.z, createDecompressedStream(task.compression, rs.getBinaryStream(1), ctx), ctx, mapping);
                }
            }
        } catch (SQLException | IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void shutdown() {
        if (!this.isRunning) {
            return;
        }
        this.isRunning = false;
        while (!this.tasks.isEmpty())
            this.tasks.poll();
        try {
            if (this.runner != Thread.currentThread()) {
                this.runner.join();
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        this.service.shutdown();
        this.engine.releaseRef();
        try {
            this.db.close();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        this.updateCallback = null;
        this.runner = null;
    }

    @Override
    public boolean isRunning() {
        return this.isRunning;
    }

    @Override
    public WorldEngine getEngine() {
        return this.engine;
    }

    private static VarHandle create(Class<?> viewArrayClass) {
        return MethodHandles.byteArrayViewVarHandle(viewArrayClass, ByteOrder.BIG_ENDIAN);
    }

    public static final boolean HasRequiredLibraries;

    private static final VarHandle LONG = create(long[].class);
    static {
        boolean hasJDBC = false;
        try {
            Class.forName("org.sqlite.JDBC");
            Class.forName("org.tukaani.xz.XZInputStream");
            hasJDBC = true;
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            //throw new RuntimeException(e);
            Logger.warn("Unable to load sqlite JDBC or lzma decompressor, DHImporting wont be available");
        }
        HasRequiredLibraries = hasJDBC;
    }

}
