package org.example.analyzer;

import com.opencsv.CSVWriter;
import org.example.feature.TokenFeatures;

import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

/**
 * Exports TokenFeatures to CSV for further analysis (e.g. in Excel or Python).
 */
public class CsvExporter {

    private static final String[] HEADER = {
            "pair_id", "token_symbol", "token_name", "token_address",
            "created_at", "lifespan_hours", "seconds_to_first_burn",
            "liq_peak_usd", "liq_current_usd", "liq_drop_ratio",
            "liq_total_minted_usd", "liq_total_burned_usd", "burn_mint_ratio",
            "provider_count", "top_provider_share_ratio",
            "total_swaps", "total_volume_usd",
            "unique_buyers", "unique_sellers", "sell_ratio", "late_volume_ratio",
            "is_rug_pull", "rug_pull_score", "rug_pull_reason"
    };

    /**
     * Write the features list to a CSV file.
     *
     * @param features list of TokenFeatures
     * @param filePath output file path (e.g. "output/results.csv")
     */
    public void export(List<TokenFeatures> features, String filePath) throws IOException {
        try (CSVWriter writer = new CSVWriter(new FileWriter(filePath))) {
            writer.writeNext(HEADER);
            for (TokenFeatures f : features) {
                writer.writeNext(toRow(f));
            }
        }
        System.out.println("[CsvExporter] Wrote " + features.size() + " rows to " + filePath);
    }

    private String[] toRow(TokenFeatures f) {
        return new String[]{
                f.getPairId(),
                f.getTokenSymbol(),
                f.getTokenName(),
                f.getTokenAddress() != null ? f.getTokenAddress() : "",
                String.valueOf(f.getCreatedAtTimestamp()),
                String.format("%.2f", f.getLifespanSeconds() / 3600.0),
                String.valueOf(f.getSecondsToFirstBurn()),
                String.format("%.4f", f.getLicPeakUSD()),
                String.format("%.4f", f.getLiqCurrentUSD()),
                String.format("%.4f", f.getLiqDropRatio()),
                String.format("%.4f", f.getLiqTotalMintedUSD()),
                String.format("%.4f", f.getLiqTotalBurnedUSD()),
                String.format("%.4f", f.getBurnMintRatio()),
                String.valueOf(f.getProviderCount()),
                String.format("%.4f", f.getTopProviderShareRatio()),
                String.valueOf(f.getTotalSwaps()),
                String.format("%.4f", f.getTotalVolumeUSD()),
                String.valueOf(f.getUniqueBuyers()),
                String.valueOf(f.getUniqueSellers()),
                String.format("%.4f", f.getSellRatio()),
                String.format("%.4f", f.getLateVolumeRatio()),
                f.isRugPull() ? "1" : "0",
                String.format("%.4f", f.getRugPullScore()),
                f.getRugPullReason()
        };
    }
}
