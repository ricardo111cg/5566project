package org.example;

import org.example.analyzer.CsvExporter;
import org.example.analyzer.StatisticsAnalyzer;
import org.example.collector.MockDataCollector;
import org.example.collector.UniswapGraphCollector;
import org.example.detector.RugPullDetector;
import org.example.feature.FeatureExtractor;
import org.example.feature.TokenFeatures;
import org.example.model.LiquidityEvent;
import org.example.model.PairInfo;
import org.example.model.SwapEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Main entry point for Project 13:
 *   Detecting and Characterizing Rug Pull Scams on Uniswap DEX
 *
 * Pipeline:
 *   1. Collect Uniswap V2 pairs via The Graph API
 *   2. For each pair, fetch Mint/Burn/Swap events
 *   3. Extract feature vector (liquidity, lifespan, trade, provider)
 *   4. Classify as rug pull via rule-based scoring
 *   5. Print statistical report (Step 2 characterization)
 *   6. Export all features to CSV
 *
 * References:
 *   [1] SIGMETRICS 2021 - scam token characterization
 *   [2] ICSE-SEIP 2024  - rug pull risk exposure
 */
public class Main {

    // ── Configuration ─────────────────────────────────────────────────────────

    /**
     * Collect pairs created on or after this Unix timestamp.
     * 2020-09-01 00:00:00 UTC — start of the Uniswap V2 active period studied in [1]
     */
    private static final long START_TIMESTAMP = 1_598_918_400L;

    /**
     * Maximum number of pairs to fetch (set to 0 for no limit).
     * Start with a small number (e.g. 200) for a quick test run.
     */
    private static final int MAX_PAIRS = 500;

    /**
     * Maximum swap events to fetch per pair (0 = no limit).
     * Keeps individual pair queries bounded.
     */
    private static final int MAX_SWAPS_PER_PAIR = 1000;

    /**
     * Milliseconds to sleep between pair API calls to respect rate limits.
     */
    private static final long API_SLEEP_MS = 400;

    /**
     * Set to true to use offline mock data (no API key needed).
     * Set to false to fetch live data from The Graph.
     */
    private static final boolean USE_MOCK = true;

    /** Directory where output files are written. */
    private static final String OUTPUT_DIR = "output";

    /** Output CSV file path. */
    private static final String CSV_PATH = OUTPUT_DIR + "/results.csv";

    // ── Main ──────────────────────────────────────────────────────────────────

    public static void main(String[] args) throws IOException, InterruptedException {

        // Prepare output directory
        new File(OUTPUT_DIR).mkdirs();

        // Instantiate pipeline components
        UniswapGraphCollector realCollector = USE_MOCK ? null : new UniswapGraphCollector();
        MockDataCollector     mockCollector = USE_MOCK ? new MockDataCollector() : null;
        FeatureExtractor      extractor = new FeatureExtractor();
        RugPullDetector       detector  = new RugPullDetector();
        StatisticsAnalyzer    analyzer  = new StatisticsAnalyzer();
        CsvExporter           exporter  = new CsvExporter();

        // ── Step 1: Collect pairs ─────────────────────────────────────────────
        System.out.println("=".repeat(60));
        System.out.println("  STEP 1 — Collecting Uniswap V2 pairs");
        System.out.printf ("  start_ts=%d  max_pairs=%d%n", START_TIMESTAMP, MAX_PAIRS);
        System.out.println("=".repeat(60));

        List<PairInfo> pairs = USE_MOCK
                ? mockCollector.fetchPairs(START_TIMESTAMP, MAX_PAIRS)
                : realCollector.fetchPairs(START_TIMESTAMP, MAX_PAIRS);
        System.out.printf("%nFetched %d pairs total.%n%n", pairs.size());

        // ── Step 2: Process each pair ─────────────────────────────────────────
        System.out.println("=".repeat(60));
        System.out.println("  STEP 2 — Extracting features & detecting rug pulls");
        System.out.println("=".repeat(60));

        List<TokenFeatures> allFeatures = new ArrayList<>();
        int processed = 0;
        int errors    = 0;

        for (PairInfo pair : pairs) {
            try {
                // Fetch liquidity and swap events for this pair
                List<LiquidityEvent> mints, burns;
                List<SwapEvent> swaps;
                if (USE_MOCK) {
                    mints = mockCollector.fetchMints(pair.getId());
                    burns = mockCollector.fetchBurns(pair.getId());
                    swaps = mockCollector.fetchSwaps(pair.getId(), MAX_SWAPS_PER_PAIR);
                } else {
                    mints = realCollector.fetchMints(pair.getId());
                    Thread.sleep(API_SLEEP_MS);
                    burns = realCollector.fetchBurns(pair.getId());
                    Thread.sleep(API_SLEEP_MS);
                    swaps = realCollector.fetchSwaps(pair.getId(), MAX_SWAPS_PER_PAIR);
                    Thread.sleep(API_SLEEP_MS);
                }

                // Extract features, then classify
                TokenFeatures features = extractor.extract(pair, mints, burns, swaps);
                detector.detect(features);
                allFeatures.add(features);

                processed++;

                // Progress update every 20 pairs
                if (processed % 20 == 0) {
                    long rugCount = allFeatures.stream().filter(TokenFeatures::isRugPull).count();
                    System.out.printf("[Progress] %d/%d pairs processed  |  rug pulls so far: %d%n",
                            processed, pairs.size(), rugCount);
                }

            } catch (IOException e) {
                errors++;
                System.err.printf("[WARN] Failed to process pair %s: %s%n", pair.getId(), e.getMessage());
            }
        }

        System.out.printf("%nProcessing complete. Pairs processed: %d  |  errors: %d%n%n",
                processed, errors);

        // ── Step 3: Statistical report (characterization) ─────────────────────
        System.out.println("=".repeat(60));
        System.out.println("  STEP 3 — Statistical Report");
        System.out.println("=".repeat(60));
        analyzer.printReport(allFeatures);

        // ── Step 4: Export to CSV ──────────────────────────────────────────────
        System.out.println("=".repeat(60));
        System.out.println("  STEP 4 — Exporting results to CSV");
        System.out.println("=".repeat(60));
        exporter.export(allFeatures, CSV_PATH);
        System.out.println("Done. Results written to: " + CSV_PATH);
    }
}
