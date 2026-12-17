package com.example.aerocrops;

import com.example.aerocrops.scanner.ui.AgronomistVoicePlayer;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class VoiceChunkingTest {

    @Test
    public void shortTextStaysSingleChunk() {
        String text = "Your tomato leaf looks healthy and vibrant. Re-scan in seven days.";
        List<String> chunks = AgronomistVoicePlayer.splitIntoNaturalChunks(text);
        assertEquals(1, chunks.size());
        assertEquals(text, chunks.get(0));
    }

    @Test
    public void longReportSplitsIntoFastOpeningChunkAndFollowUpChunks() {
        String text = "Looking at your tomato leaf, it shows Early Blight, likely linked to Alternaria solani. "
                + "Early-stage fungal leaf spot is localized to lower foliage and is treatable today. "
                + "First, remove the spotted lower leaves into a sealed bag and wipe your shears with seventy percent alcohol between plants. "
                + "Next, apply a copper or biological fungicide on a dry morning with at least four hours before rainfall. "
                + "Finally, mulch the soil base to prevent rain splash and re-scan nearby plants in three days.";

        List<String> chunks = AgronomistVoicePlayer.splitIntoNaturalChunks(text);
        assertTrue("Expected at least 2 chunks for instant playback start", chunks.size() >= 2);
        assertTrue("First chunk should be short enough for fast synthesis", chunks.get(0).length() <= 200);
        String rejoined = String.join(" ", chunks);
        assertEquals(text, rejoined);
    }
}
