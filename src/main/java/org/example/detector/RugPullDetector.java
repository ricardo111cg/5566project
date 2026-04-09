package org.example.detector;

import org.example.feature.TokenFeatures;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based Rug Pull detector.
 *
 * Each rule contributes a score in [0, 1]. The final rugPullScore is the
 * weighted average of fired rules. A pair is classified as a rug pull if
 * the score exceeds SCORE_THRESHOLD.
 *
 * Rules are inspired by:
 *   [1] SIGMETRICS 2021 - scam token characterization
 *   [2] ICSE-SEIP 2024  - rug pull risk exposure
 */
public class RugPullDetector {

    // ── Thresholds ────────────────────────────────────────────────────────────

    /** Minimum peak liquidity (USD) to consider a pair worth analysing */
    public static final double MIN_LIQUIDITY_USD = 1_000.0;

    /** Liquidity drop ratio above which we flag (90% drop = suspicious) */
    public static final double LIQUIDITY_DROP_THRESHOLD = 0.90;

    /** Burn-to-mint ratio above which we flag (>= 0.95 = almost fully drained) */
    public static final double BURN_MINT_THRESHOLD = 0.95;

    /** Max seconds from creation to first large burn to flag as fast rug */
    public static final long FAST_RUG_SECONDS = 7 * 24 * 3600L; // 7 days

    /** Provider share ratio above which pair is considered centralized */
    public static final double CENTRALIZED_PROVIDER_THRESHOLD = 0.90;

    /** Minimum liquidity peak (USD) to apply strict rules */
    public static final double STRICT_RULES_MIN_LIQUIDITY = 10_000.0;

    /** Final score threshold for rug pull classification */
    public static final double SCORE_THRESHOLD = 0.50;

    // ── Rule weights (must sum close to 1.0 when all fire) ───────────────────
    private static final double W_LIQUIDITY_DROP   = 0.35;
    private static final double W_BURN_MINT         = 0.25;
    private static final double W_FAST_RUG          = 0.20;
    private static final double W_CENTRALIZED       = 0.10;
    private static final double W_NO_SELLERS        = 0.10; // honeypot signal

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Classify a single token pair and populate the rugPull* fields in-place.
     *
     * @param f TokenFeatures (must already be extracted)
     * @return the same features object with detection results filled in
     */
    public TokenFeatures detect(TokenFeatures f) {
        // Skip pairs with negligible liquidity (noise)
        if (f.getLicPeakUSD() < MIN_LIQUIDITY_USD) {
            f.setRugPull(false);
            f.setRugPullScore(0.0);
            f.setRugPullReason("SKIP: peak liquidity below $" + MIN_LIQUIDITY_USD);
            return f;
        }

        List<String> reasons = new ArrayList<>();
        double score = 0.0;

        // ── Rule 1: Large liquidity drop ──────────────────────────────────────
        if (f.getLiqDropRatio() >= LIQUIDITY_DROP_THRESHOLD) {
            score += W_LIQUIDITY_DROP;
            reasons.add(String.format("LIQ_DROP=%.1f%%", f.getLiqDropRatio() * 100));
        } else if (f.getLiqDropRatio() >= 0.70) {
            // Partial credit for significant but not extreme drops
            score += W_LIQUIDITY_DROP * (f.getLiqDropRatio() - 0.70) / (LIQUIDITY_DROP_THRESHOLD - 0.70);
        }

        // ── Rule 2: High burn-to-mint ratio ───────────────────────────────────
        if (f.getBurnMintRatio() >= BURN_MINT_THRESHOLD) {
            score += W_BURN_MINT;
            reasons.add(String.format("BURN_MINT=%.2f", f.getBurnMintRatio()));
        } else if (f.getBurnMintRatio() >= 0.70) {
            score += W_BURN_MINT * (f.getBurnMintRatio() - 0.70) / (BURN_MINT_THRESHOLD - 0.70);
        }

        // ── Rule 3: Fast rug (burn happened very quickly after creation) ───────
        if (f.getFirstBurnTimestamp() > 0 && f.getSecondsToFirstBurn() <= FAST_RUG_SECONDS) {
            // Scale: <= 1 day = full weight, 7 days = 0 weight
            double daysToFirstBurn = f.getSecondsToFirstBurn() / 86400.0;
            double fastScore = W_FAST_RUG * Math.max(0, (7.0 - daysToFirstBurn) / 7.0);
            score += fastScore;
            if (daysToFirstBurn <= 1) {
                reasons.add(String.format("FAST_RUG=%.1fh", f.getSecondsToFirstBurn() / 3600.0));
            }
        }

        // ── Rule 4: Highly centralized liquidity provision ────────────────────
        if (f.getTopProviderShareRatio() >= CENTRALIZED_PROVIDER_THRESHOLD) {
            score += W_CENTRALIZED;
            reasons.add(String.format("CENTRALIZED=%.1f%%", f.getTopProviderShareRatio() * 100));
        }

        // ── Rule 5: Honeypot signal – many buyers but zero/few sellers ─────────
        if (f.getUniqueBuyers() > 10 && f.getUniqueSellers() == 0) {
            score += W_NO_SELLERS;
            reasons.add("HONEYPOT_NO_SELLERS");
        } else if (f.getUniqueBuyers() > 10 && f.getSellRatio() < 0.05) {
            score += W_NO_SELLERS * 0.5;
            reasons.add(String.format("LOW_SELL_RATIO=%.1f%%", f.getSellRatio() * 100));
        }

        // ── Classification ────────────────────────────────────────────────────
        f.setRugPullScore(Math.min(score, 1.0));
        f.setRugPull(score >= SCORE_THRESHOLD);
        f.setRugPullReason(reasons.isEmpty() ? "NONE" : String.join("; ", reasons));

        return f;
    }

    /**
     * Batch detect on a list of TokenFeatures.
     */
    public List<TokenFeatures> detectAll(List<TokenFeatures> features) {
        features.forEach(this::detect);
        return features;
    }
}
