package org.example.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Represents a Swap transaction on a Uniswap V2 pair.
 * Used to analyze trading activity and detect honeypot patterns
 * (i.e. buys always succeed but sells always fail).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class SwapEvent {

    /** Transaction hash */
    private String id;

    /** Unix timestamp */
    private long timestamp;

    /** Pair this swap occurred on */
    private String pairId;

    /** Address that initiated the swap (usually the router) */
    private String sender;

    /** Recipient of the output tokens */
    private String to;

    /** Amount of token0 received by the pair (sold into the pool) */
    private double amount0In;

    /** Amount of token1 received by the pair (sold into the pool) */
    private double amount1In;

    /** Amount of token0 sent out of the pair (bought from the pool) */
    private double amount0Out;

    /** Amount of token1 sent out of the pair (bought from the pool) */
    private double amount1Out;

    /** USD value of the swap */
    private double amountUSD;

    // -------------------------------------------------------------------------
    // Getters and setters
    // -------------------------------------------------------------------------

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getPairId() { return pairId; }
    public void setPairId(String pairId) { this.pairId = pairId; }

    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }

    public String getTo() { return to; }
    public void setTo(String to) { this.to = to; }

    public double getAmount0In() { return amount0In; }
    public void setAmount0In(double amount0In) { this.amount0In = amount0In; }

    public double getAmount1In() { return amount1In; }
    public void setAmount1In(double amount1In) { this.amount1In = amount1In; }

    public double getAmount0Out() { return amount0Out; }
    public void setAmount0Out(double amount0Out) { this.amount0Out = amount0Out; }

    public double getAmount1Out() { return amount1Out; }
    public void setAmount1Out(double amount1Out) { this.amount1Out = amount1Out; }

    public double getAmountUSD() { return amountUSD; }
    public void setAmountUSD(double amountUSD) { this.amountUSD = amountUSD; }

    /**
     * Determine if this swap is a "buy" of token0 (i.e., token1 flows in, token0 flows out).
     */
    public boolean isBuyToken0() {
        return amount1In > 0 && amount0Out > 0;
    }

    /**
     * Determine if this swap is a "sell" of token0 (i.e., token0 flows in, token1 flows out).
     */
    public boolean isSellToken0() {
        return amount0In > 0 && amount1Out > 0;
    }

    @Override
    public String toString() {
        return String.format("SwapEvent{pair=%s, $%.2f, ts=%d}", pairId, amountUSD, timestamp);
    }
}
