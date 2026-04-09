package org.example.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Represents a Uniswap V2 liquidity pair (pool).
 * Each pair holds two tokens and tracks all liquidity and swap activity.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PairInfo {

    /** Pair contract address */
    private String id;

    /** Token 0 of the pair */
    private TokenInfo token0;

    /** Token 1 of the pair */
    private TokenInfo token1;

    /** Current reserve of token0 */
    private double reserve0;

    /** Current reserve of token1 */
    private double reserve1;

    /** Current total liquidity in USD */
    private double reserveUSD;

    /** All-time volume in USD */
    private double volumeUSD;

    /** Total number of transactions */
    private long txCount;

    /** Unix timestamp of the block when this pair was created */
    private long createdAtTimestamp;

    /** Block number when this pair was created */
    private long createdAtBlockNumber;

    // -------------------------------------------------------------------------
    // Getters and setters
    // -------------------------------------------------------------------------

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public TokenInfo getToken0() { return token0; }
    public void setToken0(TokenInfo token0) { this.token0 = token0; }

    public TokenInfo getToken1() { return token1; }
    public void setToken1(TokenInfo token1) { this.token1 = token1; }

    public double getReserve0() { return reserve0; }
    public void setReserve0(double reserve0) { this.reserve0 = reserve0; }

    public double getReserve1() { return reserve1; }
    public void setReserve1(double reserve1) { this.reserve1 = reserve1; }

    public double getReserveUSD() { return reserveUSD; }
    public void setReserveUSD(double reserveUSD) { this.reserveUSD = reserveUSD; }

    public double getVolumeUSD() { return volumeUSD; }
    public void setVolumeUSD(double volumeUSD) { this.volumeUSD = volumeUSD; }

    public long getTxCount() { return txCount; }
    public void setTxCount(long txCount) { this.txCount = txCount; }

    public long getCreatedAtTimestamp() { return createdAtTimestamp; }
    public void setCreatedAtTimestamp(long createdAtTimestamp) { this.createdAtTimestamp = createdAtTimestamp; }

    public long getCreatedAtBlockNumber() { return createdAtBlockNumber; }
    public void setCreatedAtBlockNumber(long createdAtBlockNumber) { this.createdAtBlockNumber = createdAtBlockNumber; }

    /** Convenience: get the non-WETH / non-stablecoin token (the "project" token) */
    public String getProjectTokenAddress() {
        // WETH address on mainnet
        final String WETH = "0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2";
        if (token0 != null && WETH.equalsIgnoreCase(token0.getId())) {
            return token1 != null ? token1.getId() : null;
        }
        return token0 != null ? token0.getId() : null;
    }

    @Override
    public String toString() {
        String t0 = token0 != null ? token0.getSymbol() : "?";
        String t1 = token1 != null ? token1.getSymbol() : "?";
        return String.format("PairInfo{id='%s', %s/%s, liq=$%.2f, vol=$%.2f, txs=%d}",
                id, t0, t1, reserveUSD, volumeUSD, txCount);
    }
}
