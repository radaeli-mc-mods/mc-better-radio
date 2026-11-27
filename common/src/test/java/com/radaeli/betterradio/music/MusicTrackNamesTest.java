package com.radaeli.betterradio.music;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicTrackNamesTest {
    @Test public void separatesLocalizedDiscMetadataWithoutLosingHyphensInTitle() {
        assertEquals(new MusicTrackNames.DiscName("Creator - Music Box", "Lena Raine"),
                MusicTrackNames.discName("Lena Raine - Creator - Music Box"));
        assertEquals(new MusicTrackNames.DiscName("Música longa", "Artista"),
                MusicTrackNames.discName(" Artista - Música longa "));
    }

    @Test public void keepsDescriptionsWithoutACompleteArtistAndTitle() {
        for (String description : new String[]{"Song", "Song-Name", " - Song", "Artist - ", ""}) {
            assertEquals(new MusicTrackNames.DiscName(description, ""), MusicTrackNames.discName(description));
        }
    }

    @Test public void formatsBackgroundTitlesWithoutInventingAnArtist() {
        assertEquals("Nether - Chrysopoeia", MusicTrackNames.backgroundTitle(new MusicTrack("minecraft:music/game/nether/chrysopoeia")));
        assertEquals("Mice on Venus", MusicTrackNames.backgroundTitle(new MusicTrack("example:music/mice_on_venus")));
    }
}
