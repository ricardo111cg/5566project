package org.example.feature;

import org.example.model.LiquidityEvent;
import org.example.model.PairInfo;
import org.example.model.SwapEvent;
import org.example.model.TokenInfo;

import java.util.*;

/**
 * Computes a TokenFeatures vector from raw on-chain data for a single pair.
 *
 * Input:  PairInfo + list of LiquidityEvent (mints+burns) + list of SwapEvent
 * Output: TokenFeatures (ready for detection)
 */
public class FeatureExtractor {

    /**
     * Extract all features for a pair.
     *
     * @param pair   pair metadata
     * @param mints  all Mint events for this pair (sorted by timestamp asc)
     * @param burns  all Burn events for this pair (sorted by timestamp asc)
     * @param swaps  all Swap events for this pair (sorted by timestamp asc)
     * @return populated TokenFeatures
     */
    public TokenFeatures extract(PairInfo pair,
                                 List<LiquidityEvent> mints,
                                 List<LiquidityEvent> burns,
                                 List<SwapEvent> swaps) {
        TokenFeatures f = new TokenFeatures();
        f.setPairId(pair.getId());
        f.setCreatedAtTimestamp(pair.getCreatedAtTimestamp());

        // Identify the "project" token (non-WETH side)
        TokenInfo projectToken = resolveProjectToken(pair);
        if (projectToken != null) {
            f.setTokenSymbol(projectToken.getSymbol());
            f.setTokenName(projectToken.getName());
            f.setTokenAddress(projectToken.getId());
        } else {
            f.setTokenSymbol("UNKNOWN");
            f.setTokenName("UNKNOWN");
        }

        // ── Liquidity features ────────────────────────────────────────────────
        extractLiquidityFeatures(f, pair, mints, burns);

        // ── Lifespan features ─────────────────────────────────────────────────
        extractLifespanFeatures(f, mints, burns, swaps);

        // ── Trade features ────────────────────────────────────────────────────
        extractTradeFeatures(f, pair, swaps);

        return f;
    }

    // -------------------------------------------------------------------------
    // Liquidity Feature Extraction
    // -------------------------------------------------------------------------

    private void extractLiquidityFeatures(TokenFeatures f, PairInfo pair,
                                           List<LiquidityEvent> mints,
                                           List<LiquidityEvent> burns) {
        // Total minted and burned USD
        double totalMinted = mints.stream().mapToDouble(LiquidityEvent::getAmountUSD).sum();
        double totalBurned  = burns.stream().mapToDouble(LiquidityEvent::getAmountUSD).sum();

        f.setLiqTotalMintedUSD(totalMinted);
        f.setLiqTotalBurnedUSD(totalBurned);

        // Burn-to-mint ratio
        double burnMintRatio = totalMinted > 0 ? totalBurned / totalMinted : 0.0;
        f.setBurnMintRatio(burnMintRatio);

        // Current liquidity (from pair snapshot)
        double currentLiq = pair.getReserveUSD();
        f.setLiqCurrentUSD(currentLiq);

        // Peak liquidity: running sum of (mint - burn) at each event
        double peakLiq = computePeakLiquidity(mints, burns, currentLiq);
        f.setLicPeakUSD(peakLiq);

        // Liquidity drop ratio: (peak - current) / peak
        double dropRatio = peakLiq > 0 ? (peakLiq - currentLiq) / peakLiq : 0.0;
        f.setLiqDropRatio(Math.min(dropRatio, 1.0)); // cap at 100%

        // Provider analysis
        Map<String, Double> providerMints = new HashMap<>();
        for (LiquidityEvent mint : mints) {
            String sender = mint.getSender();
            providerMints.merge(sender, mint.getAmountUSD(), Double::sum);
        }
        f.setProviderCount(providerMints.size());

        if (!providerMints.isEmpty()) {
            double maxShare = providerMints.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
            f.setTopProviderShareRatio(totalMinted > 0 ? maxShare / totalMinted : 1.0);
        } else {
            f.setTopProviderShareRatio(1.0); // unknown = assume concentrated
        }
    }

    /**
     * Simulate the liquidity level over time by interleaving mint/burn events,
     * returning the maximum level seen.
     */
    private double computePeakLiquidity(List<LiquidityEvent> mints,
                                         List<LiquidityEvent> burns,
                                         double currentLiq) {
        // Merge all events sorted by timestamp
        List<LiquidityEvent> all = new ArrayList<>();
        all.addAll(mints);
        all.addAll(burns);
        all.sort(Comparator.comparingLong(LiquidityEvent::getTimestamp));

        double running = 0.0;
        double peak = 0.0;

        for (LiquidityEvent e : all) {
            if (e.getEventType() == LiquidityEvent.EventType.MINT) {
                running += e.getAmountUSD();
            } else {
                running -= e.getAmountUSD();
                if (running < 0) running = 0;
            }
            if (running > peak) peak = running;
        }

        // If no events gave us a peak, use the current value as floor
        return Math.max(peak, currentLiq);
    }

    // -------------------------------------------------------------------------
    // Lifespan Feature Extraction
    // -------------------------------------------------------------------------

    private void extractLifespanFeatures(TokenFeatures f,
                                          List<LiquidityEvent> mints,
                                          List<LiquidityEvent> burns,
                                          List<SwapEvent> swaps) {
        long created = f.getCreatedAtTimestamp();

        // First burn timestamp
        long firstBurn = burns.stream()
                .mapToLong(LiquidityEvent::getTimestamp)
                .min()
                .orElse(0L);
        f.setFirstBurnTimestamp(firstBurn);
        f.setSecondsToFirstBurn(firstBurn > 0 ? firstBurn - created : 0L);

        // Last event timestamp (latest among mints, burns, swaps)
        long lastEvent = created;
        if (!mints.isEmpty()) lastEvent = Math.max(lastEvent, mints.get(mints.size()-1).getTimestamp());
        if (!burns.isEmpty()) lastEvent = Math.max(lastEvent, burns.get(burns.size()-1).getTimestamp());
        if (!swaps.isEmpty()) lastEvent = Math.max(lastEvent, swaps.get(swaps.size()-1).getTimestamp());

        f.setLifespanSeconds(lastEvent - created);
    }

    // -------------------------------------------------------------------------
    // Trade Feature Extraction
    // -------------------------------------------------------------------------

    private void extractTradeFeatures(TokenFeatures f, PairInfo pair, List<SwapEvent> swaps) {
        f.setTotalSwaps(swaps.size());
        f.setTotalVolumeUSD(pair.getVolumeUSD());

        if (swaps.isEmpty()) {
            f.setUniqueBuyers(0);
            f.setUniqueSellers(0);
            f.setSellRatio(0.0);
            f.setLateVolumeRatio(0.0);
            return;
        }

        // Determine which token position is the "project token" (non-WETH)
        // token0 = project token if token1 is WETH, otherwise token0 is WETH and token1 is project
        final String WETH = "0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2";
        boolean token0IsProject = pair.getToken1() != null
                && WETH.equalsIgnoreCase(pair.getToken1().getId());

        Set<String> buyers  = new HashSet<>();
        Set<String> sellers = new HashSet<>();
        long buyCount  = 0;
        long sellCount = 0;

        long lifespan = f.getLifespanSeconds();
        long cutoff   = f.getCreatedAtTimestamp() + (long)(lifespan * 0.9); // last 10% of life
        double lateVolume  = 0.0;
        double totalVolume = 0.0;

        for (SwapEvent s : swaps) {
            totalVolume += s.getAmountUSD();
            if (s.getTimestamp() >= cutoff) lateVolume += s.getAmountUSD();

            boolean isBuy  = token0IsProject ? s.isBuyToken0()  : s.isBuyToken0() == false;
            boolean isSell = token0IsProject ? s.isSellToken0() : s.isSellToken0() == false;

            if (isBuy) { buyers.add(s.getTo()); buyCount++; }
            if (isSell) { sellers.add(s.getSender()); sellCount++; }
        }

        f.setUniqueBuyers(buyers.size());
        f.setUniqueSellers(sellers.size());

        long totalTrades = buyCount + sellCount;
        f.setSellRatio(totalTrades > 0 ? (double) sellCount / totalTrades : 0.0);
        f.setLateVolumeRatio(totalVolume > 0 ? lateVolume / totalVolume : 0.0);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private TokenInfo resolveProjectToken(PairInfo pair) {
        final String WETH = "0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2";
        // Common stablecoins
        final Set<String> STABLE = new HashSet<>(Arrays.asList(
                "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48", // USDC
                "0xdac17f958d2ee523a2206206994597c13d831ec7", // USDT
                "0x6b175474e89094c44da98b954eedeac495271d0f"  // DAI
        ));
        TokenInfo t0 = pair.getToken0();
        TokenInfo t1 = pair.getToken1();
        if (t0 == null) return t1;
        if (t1 == null) return t0;
        if (WETH.equalsIgnoreCase(t0.getId()) || STABLE.contains(t0.getId().toLowerCase())) return t1;
        return t0;
    }
}
