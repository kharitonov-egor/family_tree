package com.egakh.familytree.frame;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FrameUploadsTest {
    private static final UUID PLAYER = new UUID(1, 1), OTHER = new UUID(2, 2);

    private static byte[] tile(int color) {
        byte[] colors = new byte[FrameGrid.TILE_BYTES];
        java.util.Arrays.fill(colors, (byte) color);
        return colors;
    }

    @Test void aPictureIsCompleteOnceEveryTileArrivedInAnyOrder() {
        FrameUploads uploads = new FrameUploads();
        UUID request = UUID.randomUUID();
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(PLAYER, request, 2, 1, 1, "Fern", tile(9)).status());
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(PLAYER, request, 2, 1, 1, "Fern", tile(9)).status(),
                "the same tile twice doesn't count twice");
        FrameUploads.Outcome done = uploads.accept(PLAYER, request, 2, 1, 0, "Fern", tile(8));
        assertEquals(FrameUploads.Status.COMPLETE, done.status());
        assertEquals(2, done.picture().columns());
        assertEquals(1, done.picture().rows());
        assertEquals("Fern", done.picture().title());
        assertEquals(8, done.picture().tiles()[0][0]);
        assertEquals(9, done.picture().tiles()[1][0]);
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(PLAYER, request, 2, 1, 0, "Fern", tile(8)).status(),
                "a finished upload is gone, so its id starts a new one");
    }

    @Test void aNewRequestReplacesAnUnfinishedOneAndPlayersDontMix() {
        FrameUploads uploads = new FrameUploads();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        uploads.accept(PLAYER, first, 2, 1, 0, "", tile(8));
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(OTHER, first, 2, 1, 1, "", tile(8)).status());
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(PLAYER, second, 2, 1, 1, "", tile(8)).status());
        assertEquals(FrameUploads.Status.COMPLETE, uploads.accept(PLAYER, second, 2, 1, 0, "", tile(8)).status());
        uploads.forget(OTHER);
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(OTHER, first, 2, 1, 0, "", tile(8)).status());
    }

    @Test void theServerKeepsItsOwnCopyOfATile() {
        FrameUploads uploads = new FrameUploads();
        byte[] sent = tile(8);
        UUID request = UUID.randomUUID();
        uploads.accept(PLAYER, request, 2, 1, 0, "", sent);
        sent[0] = 100;
        assertEquals(8, uploads.accept(PLAYER, request, 2, 1, 1, "", tile(8)).picture().tiles()[0][0]);
    }

    @Test void anythingOutOfBoundsIsRefusedAndDropsTheUpload() {
        FrameUploads uploads = new FrameUploads();
        UUID request = UUID.randomUUID();
        FrameUploads.Status invalid = FrameUploads.Status.INVALID;
        assertEquals(invalid, uploads.accept(PLAYER, request, FrameGrid.MAX_COLUMNS + 1, 1, 0, "", tile(8)).status());
        assertEquals(invalid, uploads.accept(PLAYER, request, 1, 0, 0, "", tile(8)).status());
        assertEquals(invalid, uploads.accept(PLAYER, request, 2, 1, 2, "", tile(8)).status());
        assertEquals(invalid, uploads.accept(PLAYER, request, 2, 1, -1, "", tile(8)).status());
        assertEquals(invalid, uploads.accept(PLAYER, request, 2, 1, 0, "x".repeat(FrameUploads.MAX_TITLE + 1), tile(8)).status());
        assertEquals(invalid, uploads.accept(PLAYER, request, 2, 1, 0, "", new byte[FrameGrid.TILE_BYTES - 1]).status());
        assertEquals(invalid, uploads.accept(PLAYER, request, 2, 1, 0, "", tile(MapPalette.COLORS)).status(),
                "a color the game doesn't know");
        uploads.accept(PLAYER, request, 2, 1, 0, "", tile(8));
        assertEquals(invalid, uploads.accept(PLAYER, request, 1, 2, 1, "", tile(8)).status(), "the size changed mid-upload");
        assertEquals(FrameUploads.Status.WAITING, uploads.accept(PLAYER, request, 2, 1, 1, "", tile(8)).status(),
                "the refused upload's first tile is gone");
    }

    @Test void aRefusedRequestIsMarkedFromItsFirstTileUntilThePlayerLeaves() {
        FrameUploads uploads = new FrameUploads();
        UUID request = UUID.randomUUID(), next = UUID.randomUUID();
        assertTrue(uploads.starts(PLAYER, request));
        uploads.accept(PLAYER, request, 2, 1, 0, "", tile(8));
        assertFalse(uploads.starts(PLAYER, request), "the second tile is too late for an early refusal");
        assertTrue(uploads.starts(PLAYER, next));
        assertTrue(uploads.starts(OTHER, request));

        uploads.refuse(PLAYER, request);
        assertTrue(uploads.refused(PLAYER, request));
        assertFalse(uploads.refused(PLAYER, next));
        assertFalse(uploads.refused(OTHER, request));
        assertTrue(uploads.starts(PLAYER, request), "the refusal dropped the tile that had arrived");

        uploads.forget(PLAYER);
        assertFalse(uploads.refused(PLAYER, request));
    }

    @Test void theItemNameCarriesNoFormattingOrControlCharacters() {
        assertEquals("Fern's family", FrameUploads.cleanTitle("  \u00A7kFern's\n family\u0000 ".replace("\u00A7k", "\u00A7")));
        assertEquals("", FrameUploads.cleanTitle("\u00A7\u00A7"));
    }
}
