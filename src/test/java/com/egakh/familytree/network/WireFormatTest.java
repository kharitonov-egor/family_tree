package com.egakh.familytree.network;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.network.payloads.*;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
//? if >=1.21 {
import net.minecraft.core.RegistryAccess;
//?}
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;

/** 1.20.1 encodes payloads with backported codecs. The expected bytes are shared by every target. */
class WireFormatTest {
    @Test void snapshotPagesKeepTheirByteLayout() {
        AnimalRecord pet = new AnimalRecord(new UUID(1, 2), "minecraft:wolf", "Rover", false, new UUID(3, 4), null,
                7, 1234, true, 15L, null, new UUID(5, 6), "Owner", "minecraft:pale",
                new AnimalRecord.LastSeen(1.5, 64, -8, "minecraft:overworld", 14), new AnimalRecord.DeathCause("Creeper", null));
        pet.setTreeName("Snowball");
        pet.setVariantOrigin("new");
        AnimalRecord horse = new AnimalRecord(new UUID(9, 10), "minecraft:horse", "Clover", true, null, null,
                3, 99, false, null, null, null, null, "chestnut/white", null, null);
        horse.setHorseStats(new HorseStats(0.3375, 0.7, 30.0, null));
        var page = new SnapshotPagePayload(new UUID(7, 8), 0, 1, 2, List.of(pet, horse), 5, 100, true, false, true);
        assertEquals("0000000000000007000000000000000800010202000000000000000100000000000000020e6d696e6563726166743a776f6c6605526f76657200010000000000000003000000000000000400000000000000000700000000000004d20101000000000000"
                + "000f00010000000000000005000000000000000601054f776e6572010e6d696e6563726166743a70616c65013ff80000000000004050000000000000c020000000000000136d696e6563726166743a6f766572776f726c64000000000000000e01010743"
                + "726565706572000108536e6f7762616c6c0001036e65770000000000000009000000000000000a0f6d696e6563726166743a686f72736506436c6f766572010000000000000000000300000000000000630000000000010e63686573746e75742f776869"
                + "746500000001013fd599999999999a013fe666666666666601403e000000000000000000000000000000050000000000000064010001", bytes(SnapshotPagePayload.STREAM_CODEC, page, FriendlyByteBuf::new));
    }

    @Test void requestsAndResultsKeepTheirByteLayout() {
        assertEquals("0000000000000009000000000000000a01", bytes(OpenFamilyTreeRequest.STREAM_CODEC, new OpenFamilyTreeRequest(new UUID(9, 10), true), WireFormatTest::registryBuffer));
        assertEquals("000000000000000b000000000000000c00", bytes(DiscoverPetsRequest.STREAM_CODEC, new DiscoverPetsRequest(new UUID(11, 12), false), WireFormatTest::registryBuffer));
        assertEquals("000000000000000d000000000000000e", bytes(LocatePetRequest.STREAM_CODEC, new LocatePetRequest(new UUID(13, 14)), WireFormatTest::registryBuffer));
        assertEquals("000000000000000f000000000000001000000000000000110000000000000012084665726e20e78cab", bytes(RenamePetRequest.STREAM_CODEC, new RenamePetRequest(new UUID(15, 16), new UUID(17, 18), "Fern \u732b"), WireFormatTest::registryBuffer));
        assertEquals("0000000000000013000000000000001400000000000000150000000000000016000000000000001700000000000000180000000000000000000000000000000001", bytes(LinkParentsRequest.STREAM_CODEC, new LinkParentsRequest(new UUID(19, 20), new UUID(21, 22), new UUID(23, 24), new UUID(0, 0), true), WireFormatTest::registryBuffer));
        assertEquals("0000000000000019000000000000001aac02", bytes(LinkParentsResult.STREAM_CODEC, new LinkParentsResult(new UUID(25, 26), 300), WireFormatTest::registryBuffer));
        assertEquals("000000000000001b000000000000001c0200", bytes(RenamePetResult.STREAM_CODEC, new RenamePetResult(new UUID(27, 28), 2, Optional.empty()), WireFormatTest::registryBuffer));
        assertEquals("000000000000001d000000000000001e000000000000001f0000000000000020", bytes(WaypointRequest.STREAM_CODEC, new WaypointRequest(new UUID(29, 30), new UUID(31, 32)), WireFormatTest::registryBuffer));
        assertEquals("000000000000002100000000000000220005456d626572136d696e6563726166743a6f766572776f726c640102030405060708",
                bytes(WaypointResult.STREAM_CODEC, new WaypointResult(new UUID(33, 34), 0, "Ember", "minecraft:overworld", 0x0102030405060708L), WireFormatTest::registryBuffer));
        assertEquals("00000000000000230000000000000024000000000000002500000000000000" + "26",
                bytes(RelativesRequest.STREAM_CODEC, new RelativesRequest(new UUID(35, 36), new UUID(37, 38)), WireFormatTest::registryBuffer));
        assertEquals("00000000000000270000000000000028000000000000002900000000000000" + "2a0006436c6f7665720302"
                        + "000000000000002b000000000000002c0105456d626572" + "000000000000002d000000000000002e03044d6f7373",
                bytes(RelativesResult.STREAM_CODEC, new RelativesResult(new UUID(39, 40), new UUID(41, 42), 0, "Clover", 3,
                        List.of(new RelativesResult.Relative(new UUID(43, 44), 1, "Ember"),
                                new RelativesResult.Relative(new UUID(45, 46), 3, "Moss"))), WireFormatTest::registryBuffer));
        assertEquals("000000000000002f000000000000003000000000000000310000000000000032",
                bytes(AppraisalRequest.STREAM_CODEC, new AppraisalRequest(new UUID(47, 48), new UUID(49, 50)), WireFormatTest::registryBuffer));
        assertEquals("0000000000000033000000000000003400000000000000350000000000000036000f6d696e6563726166743a686f727365"
                        + "01013fd599999999999a013fe666666666666601403e00000000000000" + "01013fd000000000000000000000",
                bytes(AppraisalResult.STREAM_CODEC, new AppraisalResult(new UUID(51, 52), new UUID(53, 54), 0, "minecraft:horse",
                        Optional.of(new HorseStats(0.3375, 0.7, 30.0, null)),
                        new AppraisalResult.Parents(Optional.of(new HorseStats(0.25, null, null, null)), Optional.empty())),
                        WireFormatTest::registryBuffer));
        assertEquals("0000000000000037000000000000003804030b0546726564610308090a",
                bytes(FrameTileRequest.STREAM_CODEC, new FrameTileRequest(new UUID(55, 56), 4, 3, 11, "Freda", new byte[]{8, 9, 10}), WireFormatTest::registryBuffer));
        assertEquals("0000000000000039000000000000003a020c",
                bytes(FrameResult.STREAM_CODEC, new FrameResult(new UUID(57, 58), FrameResult.Status.NEED_MAPS, 12), WireFormatTest::registryBuffer));
        assertEquals("0c7b2272756c6573223a5b5d7d", bytes(BreedingRulesPayload.STREAM_CODEC, new BreedingRulesPayload("{\"rules\":[]}"), WireFormatTest::registryBuffer));
    }

    /** A tile of a framed tree has to fit what Minecraft 1.20.1 lets a client send. */
    @Test void aFullFrameTileStaysUnderTheServerboundLimit() {
        byte[] colors = new byte[com.egakh.familytree.frame.FrameGrid.TILE_BYTES];
        java.util.Arrays.fill(colors, (byte) 34);
        String hex = bytes(FrameTileRequest.STREAM_CODEC, new FrameTileRequest(new UUID(1, 2), 8, 6, 47,
                "\u732b".repeat(com.egakh.familytree.frame.FrameUploads.MAX_TITLE), colors), WireFormatTest::registryBuffer);
        assertTrue(hex.length() / 2 < 32_767, hex.length() / 2 + " bytes");
        assertEquals(16 + 3 + 2 + 3 * 64 + 3 + 16_384, hex.length() / 2);
    }

    private static <B extends ByteBuf, T> String bytes(StreamCodec<? super B, T> codec, T value, Function<ByteBuf, B> wrap) {
        B buffer = wrap.apply(Unpooled.buffer());
        try {
            codec.encode(buffer, value);
            String written = ByteBufUtil.hexDump(buffer);
            T decoded = codec.decode(buffer);
            assertEquals(0, buffer.readableBytes());
            buffer.clear();
            codec.encode(buffer, decoded);
            assertEquals(written, ByteBufUtil.hexDump(buffer));
            return written;
        } finally {
            buffer.release();
        }
    }

    private static RegistryFriendlyByteBuf registryBuffer(ByteBuf buffer) {
        //? if >=1.21 {
        return new RegistryFriendlyByteBuf(buffer, RegistryAccess.EMPTY);
        //?} else {
        /*return new RegistryFriendlyByteBuf(buffer);
        *///?}
    }
}
