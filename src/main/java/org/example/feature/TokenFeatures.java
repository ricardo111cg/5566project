package org.example.feature;

/**
 * Feature vector for a single Uniswap V2 pair (token).
 *
 * These features are used by the rug pull detector.
 * Each field represents one measurable characteristic extracted from on-chain data.
 *
 * Feature categories:
 *   - Liquidity features  (liq*)
 *   - Trade features      (trade*)
 *   - Lifespan features   (life*)
 *   - Provider features   (provider*)
 */
public class TokenFeatures {

    // ── Identity ──────────────────────────────────────────────────────────────
    private String pairId;
    private String tokenSymbol;
    private String tokenName;
    private String tokenAddress;

    // ── Liquidity Features ───────────────────────────────────────────────────

    /** Peak USD liquidity ever observed */
    private double licPeakUSD;

    /** Current (latest) USD liquidity */
    private double liqCurrentUSD;

    /** Percentage drop from peak to current: (peak - current) / peak */
    private double liqDropRatio;

    /** Total USD value removed via burns */
    private double liqTotalBurnedUSD;

    /** Total USD value added via mints */
    private double liqTotalMintedUSD;

    /** Burn-to-mint ratio: totalBurned / totalMinted (>= 1 means fully drained) */
    private double burnMintRatio;

    /** Number of distinct liquidity providers (unique mint senders) */
    private int providerCount;

    /** Fraction of total minted liquidity contributed by the single largest provider */
    private double topProviderShareRatio;

    // ── Lifespan Features ────────────────────────────────────────────────────

    /** Unix timestamp when the pair was created */
    private long createdAtTimestamp;

    /** Unix timestamp of the first burn event (0 if no burns) */
    private long firstBurnTimestamp;

    /** Seconds between pair creation and first large burn (0 if no burns) */
    private long secondsToFirstBurn;

    /** Total lifespan in seconds (from creation to last observed event) */
    private long lifespanSeconds;

    // ── Trade Features ───────────────────────────────────────────────────────

    /** Total swap transactions */
    private long totalSwaps;

    /** Total USD volume traded */
    private double totalVolumeUSD;

    /** Number of unique buyer addresses */
    private int uniqueBuyers;

    /** Number of unique seller addresses */
    private int uniqueSellers;

    /** Ratio of sell count to (buy count + sell count); high ratio may indicate dump */
    private double sellRatio;

    /** Ratio of volume in last 10% of lifespan to total volume (pump-and-dump signal) */
    private double lateVolumeRatio;

    // ── Detection Result (set by detector) ───────────────────────────────────

    /** True if this pair was classified as a rug pull */
    private boolean isRugPull;

    /** Confidence score 0.0-1.0 (higher = more likely rug pull) */
    private double rugPullScore;

    /** Human-readable reason why it was flagged */
    private String rugPullReason;

    // -------------------------------------------------------------------------
    // Getters and setters (all fields)
    // -------------------------------------------------------------------------

    public String getPairId() { return pairId; }
    public void setPairId(String pairId) { this.pairId = pairId; }

    public String getTokenSymbol() { return tokenSymbol; }
    public void setTokenSymbol(String tokenSymbol) { this.tokenSymbol = tokenSymbol; }

    public String getTokenName() { return tokenName; }
    public void setTokenName(String tokenName) { this.tokenName = tokenName; }

    public String getTokenAddress() { return tokenAddress; }
    public void setTokenAddress(String tokenAddress) { this.tokenAddress = tokenAddress; }

    public double getLicPeakUSD() { return licPeakUSD; }
    public void setLicPeakUSD(double licPeakUSD) { this.licPeakUSD = licPeakUSD; }

    public double getLiqCurrentUSD() { return liqCurrentUSD; }
    public void setLiqCurrentUSD(double liqCurrentUSD) { this.liqCurrentUSD = liqCurrentUSD; }

    public double getLiqDropRatio() { return liqDropRatio; }
    public void setLiqDropRatio(double liqDropRatio) { this.liqDropRatio = liqDropRatio; }

    public double getLiqTotalBurnedUSD() { return liqTotalBurnedUSD; }
    public void setLiqTotalBurnedUSD(double liqTotalBurnedUSD) { this.liqTotalBurnedUSD = liqTotalBurnedUSD; }

    public double getLiqTotalMintedUSD() { return liqTotalMintedUSD; }
    public void setLiqTotalMintedUSD(double liqTotalMintedUSD) { this.liqTotalMintedUSD = liqTotalMintedUSD; }

    public double getBurnMintRatio() { return burnMintRatio; }
    public void setBurnMintRatio(double burnMintRatio) { this.burnMintRatio = burnMintRatio; }

    public int getProviderCount() { return providerCount; }
    public void setProviderCount(int providerCount) { this.providerCount = providerCount; }

    public double getTopProviderShareRatio() { return topProviderShareRatio; }
    public void setTopProviderShareRatio(double topProviderShareRatio) { this.topProviderShareRatio = topProviderShareRatio; }

    public long getCreatedAtTimestamp() { return createdAtTimestamp; }
    public void setCreatedAtTimestamp(long createdAtTimestamp) { this.createdAtTimestamp = createdAtTimestamp; }

    public long getFirstBurnTimestamp() { return firstBurnTimestamp; }
    public void setFirstBurnTimestamp(long firstBurnTimestamp) { this.firstBurnTimestamp = firstBurnTimestamp; }

    public long getSecondsToFirstBurn() { return secondsToFirstBurn; }
    public void setSecondsToFirstBurn(long secondsToFirstBurn) { this.secondsToFirstBurn = secondsToFirstBurn; }

    public long getLifespanSeconds() { return lifespanSeconds; }
    public void setLifespanSeconds(long lifespanSeconds) { this.lifespanSeconds = lifespanSeconds; }

    public long getTotalSwaps() { return totalSwaps; }
    public void setTotalSwaps(long totalSwaps) { this.totalSwaps = totalSwaps; }

    public double getTotalVolumeUSD() { return totalVolumeUSD; }
    public void setTotalVolumeUSD(double totalVolumeUSD) { this.totalVolumeUSD = totalVolumeUSD; }

    public int getUniqueBuyers() { return uniqueBuyers; }
    public void setUniqueBuyers(int uniqueBuyers) { this.uniqueBuyers = uniqueBuyers; }

    public int getUniqueSellers() { return uniqueSellers; }
    public void setUniqueSellers(int uniqueSellers) { this.uniqueSellers = uniqueSellers; }

    public double getSellRatio() { return sellRatio; }
    public void setSellRatio(double sellRatio) { this.sellRatio = sellRatio; }

    public double getLateVolumeRatio() { return lateVolumeRatio; }
    public void setLateVolumeRatio(double lateVolumeRatio) { this.lateVolumeRatio = lateVolumeRatio; }

    public boolean isRugPull() { return isRugPull; }
    public void setRugPull(boolean rugPull) { isRugPull = rugPull; }

    public double getRugPullScore() { return rugPullScore; }
    public void setRugPullScore(double rugPullScore) { this.rugPullScore = rugPullScore; }

    public String getRugPullReason() { return rugPullReason; }
    public void setRugPullReason(String rugPullReason) { this.rugPullReason = rugPullReason; }

    @Override
    public String toString() {
        return String.format(
                "TokenFeatures{pair=%s, token=%s, liqDrop=%.1f%%, burnMint=%.2f, " +
                "providers=%d, topShare=%.1f%%, lifespan=%dh, swaps=%d, rugPull=%b (%.2f)}",
                pairId, tokenSymbol,
                liqDropRatio * 100, burnMintRatio,
                providerCount, topProviderShareRatio * 100,
                lifespanSeconds / 3600, totalSwaps,
                isRugPull, rugPullScore);
    }
}
