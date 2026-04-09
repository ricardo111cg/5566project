package org.example.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Represents a Mint (add liquidity) or Burn (remove liquidity) event on a Uniswap V2 pair.
 *
 * Mint  → liquidity provider adds tokens, LP tokens are minted
 * Burn  → liquidity provider removes tokens, LP tokens are burned
 *
 * A sudden large Burn (especially close to 100%) is the primary signal of a Rug Pull.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class LiquidityEvent {

    public enum EventType { MINT, BURN }

    /** Transaction hash */
    private String id;

    /** MINT or BURN */
    private EventType eventType;

    /** Unix timestamp of the block containing this event */
    private long timestamp;

    /** Pair this event belongs to */
    private String pairId;

    /** Address that triggered this event (liquidity provider) */
    private String sender;

    /** Token0 amount involved */
    private double amount0;

    /** Token1 amount involved */
    private double amount1;

    /** USD value of the liquidity added/removed */
    private double amountUSD;

    /** Liquidity (LP token amount) involved */
    private double liquidity;

    // -------------------------------------------------------------------------
    // Getters and setters
    // -------------------------------------------------------------------------

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public EventType getEventType() { return eventType; }
    public void setEventType(EventType eventType) { this.eventType = eventType; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getPairId() { return pairId; }
    public void setPairId(String pairId) { this.pairId = pairId; }

    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }

    public double getAmount0() { return amount0; }
    public void setAmount0(double amount0) { this.amount0 = amount0; }

    public double getAmount1() { return amount1; }
    public void setAmount1(double amount1) { this.amount1 = amount1; }

    public double getAmountUSD() { return amountUSD; }
    public void setAmountUSD(double amountUSD) { this.amountUSD = amountUSD; }

    public double getLiquidity() { return liquidity; }
    public void setLiquidity(double liquidity) { this.liquidity = liquidity; }

    @Override
    public String toString() {
        return String.format("LiquidityEvent{%s, pair=%s, $%.2f, ts=%d}",
                eventType, pairId, amountUSD, timestamp);
    }
}
