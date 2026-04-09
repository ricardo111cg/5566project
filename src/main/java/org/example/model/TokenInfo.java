package org.example.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Represents a token on Uniswap V2.
 * Data is sourced from The Graph (Uniswap V2 subgraph).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class TokenInfo {

    /** ERC-20 contract address (lowercase) */
    private String id;

    /** Token symbol, e.g. "USDC" */
    private String symbol;

    /** Token name, e.g. "USD Coin" */
    private String name;

    /** Total number of trading pairs that include this token */
    private int pairCount;

    /** Total trade volume in USD (all-time) */
    private double tradeVolumeUSD;

    /** Total liquidity in USD at latest snapshot */
    private double totalLiquidityUSD;

    /** Number of transactions ever */
    private long txCount;

    // -------------------------------------------------------------------------
    // Getters and setters
    // -------------------------------------------------------------------------

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getSymbol() { return symbol; }
    public void setSymbol(String symbol) { this.symbol = symbol; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getPairCount() { return pairCount; }
    public void setPairCount(int pairCount) { this.pairCount = pairCount; }

    public double getTradeVolumeUSD() { return tradeVolumeUSD; }
    public void setTradeVolumeUSD(double tradeVolumeUSD) { this.tradeVolumeUSD = tradeVolumeUSD; }

    public double getTotalLiquidityUSD() { return totalLiquidityUSD; }
    public void setTotalLiquidityUSD(double totalLiquidityUSD) { this.totalLiquidityUSD = totalLiquidityUSD; }

    public long getTxCount() { return txCount; }
    public void setTxCount(long txCount) { this.txCount = txCount; }

    @Override
    public String toString() {
        return String.format("TokenInfo{id='%s', symbol='%s', name='%s', pairs=%d, vol=$%.2f, liq=$%.2f}",
                id, symbol, name, pairCount, tradeVolumeUSD, totalLiquidityUSD);
    }
}
