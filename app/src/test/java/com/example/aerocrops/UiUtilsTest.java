package com.example.aerocrops;

import com.example.aerocrops.common.UiUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class UiUtilsTest {

    @Test
    public void capitalizeWords_formatsMultiWordStrings() {
        assertEquals("Leaf Blade", UiUtils.capitalizeWords("LEAF BLADE"));
        assertEquals("Stem Vein", UiUtils.capitalizeWords("  stem   vein  "));
        assertEquals("", UiUtils.capitalizeWords("   "));
        assertEquals("", UiUtils.capitalizeWords(null));
    }

    @Test
    public void formatSeverityBadge_formatsAllTiers() {
        assertEquals("Healthy • 94% Match", UiUtils.formatSeverityBadge("healthy", 0.94));
        assertEquals("Moderate Risk • 89% Match", UiUtils.formatSeverityBadge("moderate", 0.89));
        assertEquals("High Risk • 91% Match", UiUtils.formatSeverityBadge("high", 0.91));
        assertEquals("Critical Risk • 96% Match", UiUtils.formatSeverityBadge("critical", 0.96));
        assertEquals("Healthy • 80% Match", UiUtils.formatSeverityBadge(null, 0.80));
    }

    @Test
    public void computeSpreadRiskLabel_mapsExpectedLabels() {
        assertEquals("Critical (24h)", UiUtils.computeSpreadRiskLabel("critical"));
        assertEquals("High (48h)", UiUtils.computeSpreadRiskLabel("high"));
        assertEquals("Moderate (72h)", UiUtils.computeSpreadRiskLabel("moderate"));
        assertEquals("Low (Monitor)", UiUtils.computeSpreadRiskLabel("low"));
        assertEquals("Minimal", UiUtils.computeSpreadRiskLabel("healthy"));
    }
}
