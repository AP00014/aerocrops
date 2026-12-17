package com.example.aerocrops;

import com.example.aerocrops.scanner.ui.PathologyLiveWriter;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class PathologyLiveWriterTest {

    @Test
    public void tokenizeWordsPreservesExactTextAcrossWhitespace() {
        String text = "Concentric dark brown rings   appear along\nthe lower leaf margin.";
        String[] tokens = PathologyLiveWriter.tokenizeWords(text);
        assertEquals(10, tokens.length);

        StringBuilder rejoined = new StringBuilder();
        for (String token : tokens) {
            rejoined.append(token);
        }
        assertEquals(text, rejoined.toString());
    }

    @Test
    public void tokenizeWordsHandlesSingleWordAndEmpty() {
        assertArrayEquals(new String[0], PathologyLiveWriter.tokenizeWords(""));
        assertArrayEquals(new String[]{"Healthy"}, PathologyLiveWriter.tokenizeWords("Healthy"));
    }
}
