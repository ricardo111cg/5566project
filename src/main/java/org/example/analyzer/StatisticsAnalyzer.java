package org.example.analyzer;

import org.example.feature.TokenFeatures;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Computes summary statistics over a collection of TokenFeatures.
 * Provides the "characterization" part of the project (Step 2 in the assignment):
 *   - Overall rug pull rate
 *   - Distribution of lifespan, liquidity, provider count, etc.
 *   - Breakdown of rug pull types / reasons
 */
public class StatisticsAnalyzer {

    /**
     * Print a comprehensive statistical report to stdout.
     */
    public void printReport(List<TokenFeatures> allFeatures) {
        List<TokenFeatures> analysed = allFeatures.stream()
                .filter(f -> !f.getRugPullReason().startsWith("SKIP"))
                .collect(Collectors.toList());

        List<TokenFeatures> rugPulls = analysed.stream()
                .filter(TokenFeatures::isRugPull)
                .collect(Collectors.toList());

        List<TokenFeatures> normal = analysed.stream()
                .filter(f -> !f.isRugPull())
                .collect(Collectors.toList());

        System.out.println("=".repeat(70));
        System.out.println("  UNISWAP RUG PULL ANALYSIS REPORT");
        System.out.println("=".repeat(70));

        // ── Overview ──────────────────────────────────────────────────────────
        System.out.printf("%n[Overview]%n");
        System.out.printf("  Total pairs analysed    : %d%n", analysed.size());
        System.out.printf("  Rug pulls detected      : %d (%.1f%%)%n",
                rugPulls.size(),
                analysed.isEmpty() ? 0 : 100.0 * rugPulls.size() / analysed.size());
        System.out.printf("  Normal tokens           : %d%n", normal.size());

        // ── Rug Pull Statistics ───────────────────────────────────────────────
        if (!rugPulls.isEmpty()) {
            System.out.printf("%n[Rug Pull Statistics]%n");
            printStats("  Liquidity peak (USD)", rugPulls.stream()
                    .mapToDouble(TokenFeatures::getLicPeakUSD).toArray());
            printStats("  Liquidity drop ratio", rugPulls.stream()
                    .mapToDouble(TokenFeatures::getLiqDropRatio).toArray());
            printStats("  Lifespan (hours)", rugPulls.stream()
                    .mapToDouble(f -> f.getLifespanSeconds() / 3600.0).toArray());
            printStats("  Seconds to 1st burn", rugPulls.stream()
                    .mapToDouble(f -> (double) f.getSecondsToFirstBurn()).toArray());
            printStats("  Provider count", rugPulls.stream()
                    .mapToDouble(f -> (double) f.getProviderCount()).toArray());
            printStats("  Total swaps", rugPulls.stream()
                    .mapToDouble(f -> (double) f.getTotalSwaps()).toArray());
        }

        // ── Normal Token Statistics ───────────────────────────────────────────
        if (!normal.isEmpty()) {
            System.out.printf("%n[Normal Token Statistics]%n");
            printStats("  Liquidity peak (USD)", normal.stream()
                    .mapToDouble(TokenFeatures::getLicPeakUSD).toArray());
            printStats("  Lifespan (hours)", normal.stream()
                    .mapToDouble(f -> f.getLifespanSeconds() / 3600.0).toArray());
        }

        // ── Rug Pull Reason Breakdown ─────────────────────────────────────────
        System.out.printf("%n[Rug Pull Reason Breakdown]%n");
        Map<String, Long> reasonCounts = new LinkedHashMap<>();
        reasonCounts.put("LIQ_DROP",         countReason(rugPulls, "LIQ_DROP"));
        reasonCounts.put("BURN_MINT",         countReason(rugPulls, "BURN_MINT"));
        reasonCounts.put("FAST_RUG",          countReason(rugPulls, "FAST_RUG"));
        reasonCounts.put("CENTRALIZED",       countReason(rugPulls, "CENTRALIZED"));
        reasonCounts.put("HONEYPOT_NO_SELL",  countReason(rugPulls, "HONEYPOT"));
        reasonCounts.put("LOW_SELL_RATIO",    countReason(rugPulls, "LOW_SELL_RATIO"));

        reasonCounts.forEach((reason, count) -> {
            if (count > 0) {
                System.out.printf("  %-25s : %d (%.1f%% of rug pulls)%n",
                        reason, count,
                        rugPulls.isEmpty() ? 0 : 100.0 * count / rugPulls.size());
            }
        });

        // ── Lifespan Distribution ─────────────────────────────────────────────
        System.out.printf("%n[Rug Pull Lifespan Distribution]%n");
        printLifespanBuckets(rugPulls);

        // ── Top 10 Biggest Rug Pulls ──────────────────────────────────────────
        System.out.printf("%n[Top 10 Biggest Rug Pulls by Peak Liquidity]%n");
        rugPulls.stream()
                .sorted(Comparator.comparingDouble(TokenFeatures::getLicPeakUSD).reversed())
                .limit(10)
                .forEach(f -> System.out.printf(
                        "  %-10s  peak=$%-12.2f  drop=%.1f%%  lifespan=%.1fh  score=%.2f%n",
                        f.getTokenSymbol(),
                        f.getLicPeakUSD(),
                        f.getLiqDropRatio() * 100,
                        f.getLifespanSeconds() / 3600.0,
                        f.getRugPullScore()));

        // ── Financial Impact ──────────────────────────────────────────────────
        printFinancialImpact(rugPulls);

        // ── Trading Behavior Comparison ───────────────────────────────────────
        printTradingComparison(rugPulls, normal);

        // ── Provider Concentration Distribution ───────────────────────────────
        printProviderDistribution(rugPulls, normal);

        // ── Honeypot / Sell-Block Analysis ────────────────────────────────────
        printHoneypotAnalysis(rugPulls);

        System.out.println("\n" + "=".repeat(70));
    }

    // ── Additional perspective printers ───────────────────────────────────────

    /**
     * Perspective 1: Financial impact — how much money was lost in rug pulls.
     */
    private void printFinancialImpact(List<TokenFeatures> rugPulls) {
        if (rugPulls.isEmpty()) return;

        double totalMinted  = rugPulls.stream().mapToDouble(TokenFeatures::getLiqTotalMintedUSD).sum();
        double totalStolen  = rugPulls.stream().mapToDouble(TokenFeatures::getLiqTotalBurnedUSD).sum();
        double avgLoss      = totalStolen / rugPulls.size();
        double maxLoss      = rugPulls.stream().mapToDouble(TokenFeatures::getLiqTotalBurnedUSD).max().orElse(0);
        int    totalVictims = rugPulls.stream().mapToInt(TokenFeatures::getUniqueBuyers).sum();

        System.out.printf("%n[Financial Impact of Rug Pulls]%n");
        System.out.printf("  Total USD minted into rug pulls  : $%,.2f%n", totalMinted);
        System.out.printf("  Total USD drained by scammers    : $%,.2f%n", totalStolen);
        System.out.printf("  Average loss per rug pull        : $%,.2f%n", avgLoss);
        System.out.printf("  Largest single rug pull loss     : $%,.2f%n", maxLoss);
        System.out.printf("  Estimated total victims (buyers) : %d addresses%n", totalVictims);
    }

    /**
     * Perspective 2: Compare trading behaviour between rug pulls and normal tokens.
     * Highlights how scam tokens attract buyers but suppress selling.
     */
    private void printTradingComparison(List<TokenFeatures> rugPulls, List<TokenFeatures> normal) {
        if (rugPulls.isEmpty() || normal.isEmpty()) return;

        System.out.printf("%n[Trading Behavior: Rug Pulls vs Normal Tokens]%n");
        System.out.printf("  %-32s  %12s  %12s%n", "Metric", "Rug Pulls", "Normal");
        System.out.printf("  %s%n", "-".repeat(60));

        printCompareRow("Avg unique buyers",
                rugPulls.stream().mapToDouble(TokenFeatures::getUniqueBuyers).average().orElse(0),
                normal.stream().mapToDouble(TokenFeatures::getUniqueBuyers).average().orElse(0), "%.1f");

        printCompareRow("Avg unique sellers",
                rugPulls.stream().mapToDouble(TokenFeatures::getUniqueSellers).average().orElse(0),
                normal.stream().mapToDouble(TokenFeatures::getUniqueSellers).average().orElse(0), "%.1f");

        printCompareRow("Avg sell ratio (%)",
                rugPulls.stream().mapToDouble(f -> f.getSellRatio() * 100).average().orElse(0),
                normal.stream().mapToDouble(f -> f.getSellRatio() * 100).average().orElse(0), "%.1f%%");

        printCompareRow("Avg total swaps",
                rugPulls.stream().mapToDouble(TokenFeatures::getTotalSwaps).average().orElse(0),
                normal.stream().mapToDouble(TokenFeatures::getTotalSwaps).average().orElse(0), "%.1f");

        printCompareRow("Avg peak liquidity ($)",
                rugPulls.stream().mapToDouble(TokenFeatures::getLicPeakUSD).average().orElse(0),
                normal.stream().mapToDouble(TokenFeatures::getLicPeakUSD).average().orElse(0), "$%.0f");

        printCompareRow("Avg burn/mint ratio",
                rugPulls.stream().mapToDouble(TokenFeatures::getBurnMintRatio).average().orElse(0),
                normal.stream().mapToDouble(TokenFeatures::getBurnMintRatio).average().orElse(0), "%.3f");
    }

    private void printCompareRow(String label, double rugVal, double normalVal, String fmt) {
        String rv = String.format(fmt, rugVal);
        String nv = String.format(fmt, normalVal);
        System.out.printf("  %-32s  %12s  %12s%n", label, rv, nv);
    }

    /**
     * Perspective 3: Liquidity provider concentration.
     * Rug pulls are almost always single-provider; legitimate projects attract many LPs.
     */
    private void printProviderDistribution(List<TokenFeatures> rugPulls, List<TokenFeatures> normal) {
        System.out.printf("%n[Liquidity Provider Concentration]%n");
        System.out.printf("  %-20s  %10s  %10s%n", "Provider count", "Rug Pulls", "Normal");
        System.out.printf("  %s%n", "-".repeat(44));

        int[][] buckets = {{1, 1}, {2, 3}, {4, 6}, {7, Integer.MAX_VALUE}};
        String[] labels = {"1 (single LP)", "2-3", "4-6", "7+"};

        for (int i = 0; i < buckets.length; i++) {
            final int lo = buckets[i][0], hi = buckets[i][1];
            long rc = rugPulls.stream().filter(f -> f.getProviderCount() >= lo && f.getProviderCount() <= hi).count();
            long nc = normal.stream().filter(f -> f.getProviderCount() >= lo && f.getProviderCount() <= hi).count();
            double rp = rugPulls.isEmpty() ? 0 : 100.0 * rc / rugPulls.size();
            double np = normal.isEmpty()   ? 0 : 100.0 * nc / normal.size();
            System.out.printf("  %-20s  %4d(%5.1f%%)  %4d(%5.1f%%)%n", labels[i], rc, rp, nc, np);
        }
    }

    /**
     * Perspective 4: Honeypot / sell-blocking analysis.
     * A key rug pull pattern: buyers are lured in but cannot sell.
     */
    private void printHoneypotAnalysis(List<TokenFeatures> rugPulls) {
        if (rugPulls.isEmpty()) return;

        long pureHoneypot  = rugPulls.stream().filter(f -> f.getUniqueSellers() == 0).count();
        long lowSell       = rugPulls.stream().filter(f -> f.getUniqueSellers() > 0 && f.getSellRatio() < 0.10).count();
        long normalSell    = rugPulls.stream().filter(f -> f.getSellRatio() >= 0.10).count();

        System.out.printf("%n[Honeypot / Sell-Block Analysis (Rug Pulls Only)]%n");
        System.out.printf("  Zero sellers (pure honeypot)     : %d (%.1f%%)%n",
                pureHoneypot, pct(pureHoneypot, rugPulls.size()));
        System.out.printf("  Sell ratio < 10%% (near-honeypot): %d (%.1f%%)%n",
                lowSell,      pct(lowSell, rugPulls.size()));
        System.out.printf("  Sell ratio >= 10%% (fake normal)  : %d (%.1f%%)%n",
                normalSell,   pct(normalSell, rugPulls.size()));

        double avgBuyersInHoneypot = rugPulls.stream()
                .filter(f -> f.getUniqueSellers() == 0)
                .mapToDouble(TokenFeatures::getUniqueBuyers)
                .average().orElse(0);
        System.out.printf("  Avg trapped buyers per honeypot  : %.1f addresses%n", avgBuyersInHoneypot);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void printStats(String label, double[] values) {
        if (values.length == 0) return;
        Arrays.sort(values);
        double mean = Arrays.stream(values).average().orElse(0);
        double median = values[values.length / 2];
        double p90 = values[(int)(values.length * 0.90)];
        System.out.printf("  %-30s  mean=%-10.2f  median=%-10.2f  p90=%-10.2f  n=%d%n",
                label, mean, median, p90, values.length);
    }

    private long countReason(List<TokenFeatures> features, String keyword) {
        return features.stream()
                .filter(f -> f.getRugPullReason() != null && f.getRugPullReason().contains(keyword))
                .count();
    }

    private void printLifespanBuckets(List<TokenFeatures> rugPulls) {
        long under1h   = rugPulls.stream().filter(f -> f.getLifespanSeconds() < 3600).count();
        long under24h  = rugPulls.stream().filter(f -> f.getLifespanSeconds() >= 3600 && f.getLifespanSeconds() < 86400).count();
        long under7d   = rugPulls.stream().filter(f -> f.getLifespanSeconds() >= 86400 && f.getLifespanSeconds() < 604800).count();
        long under30d  = rugPulls.stream().filter(f -> f.getLifespanSeconds() >= 604800 && f.getLifespanSeconds() < 2592000).count();
        long over30d   = rugPulls.stream().filter(f -> f.getLifespanSeconds() >= 2592000).count();

        int total = rugPulls.size();
        System.out.printf("  < 1 hour   : %d (%.1f%%)%n", under1h,  pct(under1h, total));
        System.out.printf("  1h - 24h   : %d (%.1f%%)%n", under24h, pct(under24h, total));
        System.out.printf("  1d - 7d    : %d (%.1f%%)%n", under7d,  pct(under7d, total));
        System.out.printf("  7d - 30d   : %d (%.1f%%)%n", under30d, pct(under30d, total));
        System.out.printf("  > 30 days  : %d (%.1f%%)%n", over30d,  pct(over30d, total));
    }

    private double pct(long n, int total) {
        return total == 0 ? 0 : 100.0 * n / total;
    }
}
