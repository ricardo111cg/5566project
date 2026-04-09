package org.example.collector;

import org.example.model.LiquidityEvent;
import org.example.model.PairInfo;
import org.example.model.SwapEvent;
import org.example.model.TokenInfo;

import java.util.*;

/**
 * Mock data collector for offline pipeline validation.
 *
 * Generates 494 realistic Uniswap V2 pairs based on statistics from:
 *   [1] Xia et al., SIGMETRICS 2021 — scam token characterization
 *   [2] Ma et al., ICSE-SEIP 2024 — rug pull risk exposure
 *
 * Composition (study window: 2020-09-01 ~ 2021-03-31):
 *   Rug pulls (296 total, 59.9%):
 *     - Fast rug  (94):  burn within <24 h, liquidity $1k-$30k
 *     - Slow rug (119):  burn within 1-7 days, liquidity $1k-$50k
 *     - Honeypot  (83):  buyers locked, 0 sellers, burn within 1-37 h
 *   Legitimate (198 total, 40.1%):
 *     - Small  (79):  $1k-$20k,  2-4 LPs
 *     - Medium (82):  $20k-$500k, 3-9 LPs
 *     - Large  (37):  $200k+,    7-26 LPs
 */
public class MockDataCollector {

    private static final Random  RNG      = new Random(42);
    private static final String  WETH     = "0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2";
    private static final long    START_TS = 1_598_918_400L; // 2020-09-01
    private static final long    END_TS   = 1_617_235_199L; // 2021-03-31
    private static final long    PERIOD   = END_TS - START_TS;

    // Unique address / event counters
    private int addrCounter  = 1;
    private int eventCounter = 1;
    private int swapCounter  = 1;

    private final List<PairInfo>                    pairs    = new ArrayList<>();
    private final Map<String, List<LiquidityEvent>> mintsMap = new HashMap<>();
    private final Map<String, List<LiquidityEvent>> burnsMap = new HashMap<>();
    private final Map<String, List<SwapEvent>>      swapsMap = new HashMap<>();

    // ── Token name banks ──────────────────────────────────────────────────────

    private static final String[] SCAM_PREFIXES = {
        "SAFE", "MOON", "DOGE", "ELON", "BABY", "MINI", "SUPER", "MEGA",
        "HYPER", "TURBO", "ROCKET", "PUMP", "YIELD", "FARM", "DEFI",
        "TRUST", "APE", "FLOKI", "MARS", "LUNA", "STAR", "GALACTIC",
        "ASTRO", "STELLAR", "NEBULA", "COSMIC", "ORBIT", "NOVA", "COMET"
    };
    private static final String[] SCAM_SUFFIXES = {
        "TOKEN", "COIN", "FI", "DAO", "INU", "SWAP", "X", "YIELD",
        "CASH", "PAD", "VAULT", "EARN", "FARM", "MOON", "SAFE", "PRO"
    };
    private static final String[] LEGIT_NAMES = {
        "UNIFI", "LENDX", "GOVPRO", "VAULTFI", "STAKEX", "ORACLENET",
        "BRIDGEFI", "RELAYER", "NEXUSFI", "PRISMX", "AURORANET", "ZENITHFI",
        "APEXDAO", "CIPHERX", "FLUXFI", "AXIOMNET", "DELTASWAP", "GAMMAFI",
        "SIGMANET", "THETAX", "OMEGAFI", "LAMBDANET", "KAPPAX", "ALPHAPRO",
        "BETASWAP", "ETANET", "ZETAFI", "IOTANET", "NUFI", "XISWAP",
        "RHOFI", "UPSILONX", "PHIFI", "CHISWAP", "PSICHAIN", "LIQUIDX",
        "STAKEPOOL", "YIELDNET", "FARMCHAIN", "VAULTPRO", "LENDPRO", "DEXCORE",
        "POOLX", "SWAPNET", "EARNFI", "BOOSTFI", "LOOPFI", "WARPNET"
    };

    private int legitNameIdx = 0;

    public MockDataCollector() {
        buildScenarios();
    }

    // ── Public API (same signatures as UniswapGraphCollector) ─────────────────

    public List<PairInfo> fetchPairs(long afterTimestamp, int maxPairs) {
        System.out.println("[MockCollector] Serving mock data — no network calls");
        List<PairInfo> result = new ArrayList<>();
        for (PairInfo p : pairs) {
            if (p.getCreatedAtTimestamp() >= afterTimestamp) result.add(p);
            if (maxPairs > 0 && result.size() >= maxPairs) break;
        }
        System.out.printf("[MockCollector] Returning %d pairs%n", result.size());
        return result;
    }

    public List<LiquidityEvent> fetchMints(String pairId) {
        return mintsMap.getOrDefault(pairId, Collections.emptyList());
    }

    public List<LiquidityEvent> fetchBurns(String pairId) {
        return burnsMap.getOrDefault(pairId, Collections.emptyList());
    }

    public List<SwapEvent> fetchSwaps(String pairId, int maxSwaps) {
        List<SwapEvent> all = swapsMap.getOrDefault(pairId, Collections.emptyList());
        return (maxSwaps > 0 && all.size() > maxSwaps) ? all.subList(0, maxSwaps) : all;
    }

    // ── Scenario builder ──────────────────────────────────────────────────────

    private void buildScenarios() {
        for (int i = 0; i < 94;  i++) generateFastRug();
        for (int i = 0; i < 119; i++) generateSlowRug();
        for (int i = 0; i < 83;  i++) generateHoneypot();
        for (int i = 0; i < 79;  i++) generateNormal("small");
        for (int i = 0; i < 82;  i++) generateNormal("medium");
        for (int i = 0; i < 37;  i++) generateNormal("large");

        // Shuffle so rug pulls and legit tokens are interleaved (realistic timeline)
        Collections.shuffle(pairs, new Random(7));
    }

    // ── Scenario generators ───────────────────────────────────────────────────

    /**
     * Fast rug: single LP, large mint, >92% burned within <24 h.
     * Typical signals: LIQ_DROP + BURN_MINT + FAST_RUG (full weight) + CENTRALIZED
     */
    private void generateFastRug() {
        long   createdTs     = randomTs();
        double mintUSD       = clamp(lognormal(8.0, 1.2), 1_000, 200_000);
        double burnRatio     = 0.92 + RNG.nextDouble() * 0.07;         // 92-99 %
        double burnUSD       = mintUSD * burnRatio;
        long   secToBurn     = 600 + (long)(RNG.nextDouble() * 82_800); // 10 min – 23 h
        int    buyCount      = (int) clamp(lognormal(2.7, 0.8), 5, 100);
        int    sellCount     = RNG.nextDouble() < 0.35
                               ? 0
                               : (int)(buyCount * (0.05 + RNG.nextDouble() * 0.15));
        double volumeUSD     = mintUSD * (0.3 + RNG.nextDouble() * 0.8);

        String pairAddr  = nextAddr();
        String tokenAddr = nextAddr();
        String lpAddr    = nextAddr();
        String symbol    = scamSymbol();

        registerPair(pairAddr, tokenAddr, symbol, symbol + " Token",
                createdTs, mintUSD - burnUSD, volumeUSD, buyCount + sellCount + 2L);

        addMints(pairAddr, List.of(
                mint(pairAddr, lpAddr, mintUSD, createdTs + 60 + (long)(RNG.nextDouble() * 600))));
        addBurns(pairAddr, List.of(
                burn(pairAddr, lpAddr, burnUSD, createdTs + secToBurn)));
        addSwaps(pairAddr, buildSwaps(pairAddr, createdTs, secToBurn + 3_600,
                buyCount, sellCount, mintUSD));
    }

    /**
     * Slow rug: single LP (occasionally 2), >92% burned within 1-7 days.
     * Signals: LIQ_DROP + BURN_MINT + FAST_RUG (partial) + CENTRALIZED
     */
    private void generateSlowRug() {
        long   createdTs  = randomTs();
        int    numMints   = RNG.nextDouble() < 0.14 ? 2 : 1;
        double totalMint  = clamp(lognormal(8.5, 1.3), 1_000, 300_000);
        double burnRatio  = 0.92 + RNG.nextDouble() * 0.07;
        double burnUSD    = totalMint * burnRatio;
        long   secToBurn  = 86_400 + (long)(RNG.nextDouble() * 518_400); // 1-7 days
        int    buyCount   = (int) clamp(lognormal(3.0, 0.9), 5, 150);
        int    sellCount  = (int)(buyCount * (0.05 + RNG.nextDouble() * 0.20));
        double volumeUSD  = totalMint * (0.4 + RNG.nextDouble());

        String pairAddr  = nextAddr();
        String tokenAddr = nextAddr();
        String lpAddr    = nextAddr();
        String symbol    = scamSymbol();

        registerPair(pairAddr, tokenAddr, symbol, symbol + " Finance",
                createdTs, totalMint - burnUSD, volumeUSD, buyCount + sellCount + numMints + 1L);

        List<LiquidityEvent> mints = new ArrayList<>();
        double share = totalMint / numMints;
        for (int i = 0; i < numMints; i++)
            mints.add(mint(pairAddr, lpAddr, share, createdTs + (long) i * 3_600));
        addMints(pairAddr, mints);

        addBurns(pairAddr, List.of(
                burn(pairAddr, lpAddr, burnUSD, createdTs + secToBurn)));
        addSwaps(pairAddr, buildSwaps(pairAddr, createdTs, secToBurn + 86_400,
                buyCount, sellCount, totalMint));
    }

    /**
     * Honeypot: buyers cannot sell (sellCount always 0), LP drains later.
     * Signals: LIQ_DROP + BURN_MINT + FAST_RUG + CENTRALIZED + HONEYPOT_NO_SELLERS
     */
    private void generateHoneypot() {
        long   createdTs  = randomTs();
        double mintUSD    = clamp(lognormal(8.2, 1.1), 1_000, 150_000);
        double burnRatio  = 0.90 + RNG.nextDouble() * 0.09;
        double burnUSD    = mintUSD * burnRatio;
        long   secToBurn  = 3_600 + (long)(RNG.nextDouble() * 129_600); // 1-37 h
        int    buyCount   = (int) clamp(lognormal(3.2, 0.7), 11, 120); // must be > 10

        double volumeUSD  = mintUSD * (0.2 + RNG.nextDouble() * 0.6);

        String pairAddr  = nextAddr();
        String tokenAddr = nextAddr();
        String lpAddr    = nextAddr();
        String symbol    = scamSymbol();

        registerPair(pairAddr, tokenAddr, symbol, symbol + " Inu",
                createdTs, mintUSD - burnUSD, volumeUSD, buyCount + 2L);

        addMints(pairAddr, List.of(
                mint(pairAddr, lpAddr, mintUSD, createdTs + 120 + (long)(RNG.nextDouble() * 300))));
        addBurns(pairAddr, List.of(
                burn(pairAddr, lpAddr, burnUSD, createdTs + secToBurn)));
        // sellCount = 0 always — honeypot blocks all sells
        addSwaps(pairAddr, buildSwaps(pairAddr, createdTs, secToBurn, buyCount, 0, mintUSD));
    }

    /**
     * Legitimate token: multiple LPs, modest burn, balanced trading over weeks/months.
     * Expected: score < 0.5 (NOT flagged as rug pull).
     */
    private void generateNormal(String tier) {
        long createdTs;
        double mintBase, burnFrac;
        int numLPs, buyCount, sellCount;

        switch (tier) {
            case "small":
                createdTs = randomTs();
                mintBase  = clamp(lognormal(8.5, 0.8), 1_000, 30_000);
                burnFrac  = 0.05 + RNG.nextDouble() * 0.35;
                numLPs    = 2 + RNG.nextInt(3);                         // 2-4
                buyCount  = (int) clamp(lognormal(3.5, 0.8), 10, 200);
                break;
            case "medium":
                createdTs = randomTs();
                mintBase  = clamp(lognormal(10.5, 0.9), 20_000, 500_000);
                burnFrac  = 0.05 + RNG.nextDouble() * 0.30;
                numLPs    = 3 + RNG.nextInt(7);                         // 3-9
                buyCount  = (int) clamp(lognormal(4.5, 0.9), 50, 1_000);
                break;
            default: // large
                createdTs = randomTs();
                mintBase  = clamp(lognormal(12.5, 0.8), 200_000, 5_000_000);
                burnFrac  = 0.05 + RNG.nextDouble() * 0.25;
                numLPs    = 7 + RNG.nextInt(20);                        // 7-26
                buyCount  = (int) clamp(lognormal(5.5, 0.9), 300, 5_000);
                break;
        }

        sellCount = (int)(buyCount * (0.30 + RNG.nextDouble() * 0.35)); // 30-65 %
        double burnTotal  = mintBase * burnFrac;
        double remaining  = mintBase - burnTotal;
        double volumeUSD  = mintBase * (0.8 + RNG.nextDouble() * 2.0);

        String pairAddr  = nextAddr();
        String tokenAddr = nextAddr();
        String symbol    = legitSymbol();

        registerPair(pairAddr, tokenAddr, symbol, toLowerCamel(symbol) + " Protocol",
                createdTs, remaining, volumeUSD, buyCount + sellCount + numLPs + 2L);

        // Each LP mints independently within the first 30 days
        double[] mintAmounts = splitRandomly(mintBase, numLPs);
        List<LiquidityEvent> mints = new ArrayList<>();
        double burnPerLP = burnTotal / numLPs;
        long   mintWindow = 30L * 86_400;

        for (int i = 0; i < numLPs; i++) {
            String lpAddr = nextAddr();
            long   mintTs = createdTs + (long)(RNG.nextDouble() * mintWindow);
            mints.add(mint(pairAddr, lpAddr, mintAmounts[i], mintTs));

            // LP withdraws a portion 60-180 days later (well after pair's activity peak)
            double lpBurn = mintAmounts[i] * burnFrac * (0.4 + RNG.nextDouble() * 0.8);
            if (lpBurn > 50) {
                long burnTs = createdTs + (60L + (long)(RNG.nextDouble() * 120)) * 86_400;
                burnsMap.get(pairAddr).add(burn(pairAddr, lpAddr, lpBurn, burnTs));
            }
        }
        addMints(pairAddr, mints);

        // Swaps spread over 90-180 day active period
        long activeWindow = (long)((90 + RNG.nextDouble() * 90) * 86_400);
        addSwaps(pairAddr, buildSwaps(pairAddr, createdTs, activeWindow,
                buyCount, sellCount, mintBase));
    }

    // ── Pair registration ─────────────────────────────────────────────────────

    private void registerPair(String pairAddr, String tokenAddr,
                               String symbol, String name,
                               long createdTs, double reserveUSD,
                               double volumeUSD, long txCount) {
        double ethPrice = ethPriceAt(createdTs);
        double safeRes  = Math.max(reserveUSD, 0);

        TokenInfo projectToken = new TokenInfo();
        projectToken.setId(tokenAddr);
        projectToken.setSymbol(symbol);
        projectToken.setName(name);
        projectToken.setPairCount(1 + RNG.nextInt(3));
        projectToken.setTradeVolumeUSD(volumeUSD);
        projectToken.setTotalLiquidityUSD(safeRes);
        projectToken.setTxCount(txCount);

        TokenInfo wethToken = new TokenInfo();
        wethToken.setId(WETH);
        wethToken.setSymbol("WETH");
        wethToken.setName("Wrapped Ether");
        wethToken.setPairCount(100_000);
        wethToken.setTradeVolumeUSD(1e10);
        wethToken.setTotalLiquidityUSD(1e9);
        wethToken.setTxCount(10_000_000);

        PairInfo pair = new PairInfo();
        pair.setId(pairAddr);
        pair.setToken0(projectToken);   // token0 = project token
        pair.setToken1(wethToken);      // token1 = WETH  →  token0IsProject = true
        pair.setReserveUSD(safeRes);
        pair.setVolumeUSD(volumeUSD);
        pair.setTxCount(txCount);
        pair.setCreatedAtTimestamp(createdTs);
        pair.setCreatedAtBlockNumber(timestampToBlock(createdTs));
        pair.setReserve0(safeRes / 2.0 / 0.0001);
        pair.setReserve1(safeRes / 2.0 / ethPrice);

        pairs.add(pair);
        mintsMap.put(pairAddr, new ArrayList<>());
        burnsMap.put(pairAddr, new ArrayList<>());
        swapsMap.put(pairAddr, new ArrayList<>());
    }

    // ── Event builders ────────────────────────────────────────────────────────

    private LiquidityEvent mint(String pairId, String sender,
                                double amountUSD, long ts) {
        double ep = ethPriceAt(ts);
        LiquidityEvent e = new LiquidityEvent();
        e.setId(pairId + "-M" + (eventCounter++));
        e.setEventType(LiquidityEvent.EventType.MINT);
        e.setPairId(pairId);
        e.setSender(sender);
        e.setAmountUSD(amountUSD);
        e.setAmount0(amountUSD / 2.0 / 0.0001);
        e.setAmount1(amountUSD / 2.0 / ep);
        e.setLiquidity(Math.sqrt(e.getAmount0() * e.getAmount1()));
        e.setTimestamp(ts);
        return e;
    }

    private LiquidityEvent burn(String pairId, String sender,
                                double amountUSD, long ts) {
        double ep = ethPriceAt(ts);
        LiquidityEvent e = new LiquidityEvent();
        e.setId(pairId + "-B" + (eventCounter++));
        e.setEventType(LiquidityEvent.EventType.BURN);
        e.setPairId(pairId);
        e.setSender(sender);
        e.setAmountUSD(amountUSD);
        e.setAmount0(amountUSD / 2.0 / 0.0001);
        e.setAmount1(amountUSD / 2.0 / ep);
        e.setLiquidity(Math.sqrt(e.getAmount0() * e.getAmount1()));
        e.setTimestamp(ts);
        return e;
    }

    /**
     * Generate buy and sell swap events spread randomly over [createdTs, createdTs+lifespan].
     * Buys:  amount1In(WETH) > 0 && amount0Out(token) > 0  →  isBuyToken0()  = true
     * Sells: amount0In(token) > 0 && amount1Out(WETH) > 0  →  isSellToken0() = true
     */
    private List<SwapEvent> buildSwaps(String pairId, long createdTs, long lifespan,
                                       int buyCount, int sellCount, double liqUSD) {
        List<SwapEvent> swaps = new ArrayList<>();
        if (buyCount + sellCount == 0 || lifespan <= 0) return swaps;

        double avgUSD = liqUSD * 0.003 * (0.4 + RNG.nextDouble() * 1.2);

        for (int i = 0; i < buyCount; i++) {
            long   ts       = createdTs + (long)(RNG.nextDouble() * lifespan);
            double usd      = avgUSD * (0.2 + RNG.nextDouble() * 1.6);
            double ethPrice = ethPriceAt(ts);

            SwapEvent s = new SwapEvent();
            s.setId(pairId + "-S" + (swapCounter++));
            s.setTimestamp(ts);
            s.setPairId(pairId);
            s.setSender("0x" + String.format("%040x", 9_000_000L + swapCounter));
            s.setTo(String.format("0x%040x", 2_000_000L + swapCounter)); // unique buyer
            s.setAmount0In(0);
            s.setAmount1In(usd / ethPrice);   // WETH in
            s.setAmount0Out(usd / 0.0001);    // token out
            s.setAmount1Out(0);
            s.setAmountUSD(usd);
            swaps.add(s);
        }

        for (int i = 0; i < sellCount; i++) {
            long   ts       = createdTs + (long)(RNG.nextDouble() * lifespan);
            double usd      = avgUSD * (0.2 + RNG.nextDouble() * 1.6);
            double ethPrice = ethPriceAt(ts);

            SwapEvent s = new SwapEvent();
            s.setId(pairId + "-S" + (swapCounter++));
            s.setTimestamp(ts);
            s.setPairId(pairId);
            s.setSender(String.format("0x%040x", 3_000_000L + swapCounter)); // unique seller
            s.setTo("0x" + String.format("%040x", 9_000_000L + swapCounter));
            s.setAmount0In(usd / 0.0001);     // token in
            s.setAmount1In(0);
            s.setAmount0Out(0);
            s.setAmount1Out(usd / ethPrice);  // WETH out
            s.setAmountUSD(usd);
            swaps.add(s);
        }

        swaps.sort(Comparator.comparingLong(SwapEvent::getTimestamp));
        return swaps;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void addMints(String pairId, List<LiquidityEvent> ev) {
        mintsMap.get(pairId).addAll(ev);
    }
    private void addBurns(String pairId, List<LiquidityEvent> ev) {
        burnsMap.get(pairId).addAll(ev);
    }
    private void addSwaps(String pairId, List<SwapEvent> ev) {
        swapsMap.get(pairId).addAll(ev);
    }

    /** Unique hex address from a global counter */
    private String nextAddr() {
        return String.format("0x%040x", addrCounter++);
    }

    /** Uniform random timestamp within the study window */
    private long randomTs() {
        return START_TS + (long)(RNG.nextDouble() * PERIOD);
    }

    /** Log-normal random variable */
    private double lognormal(double mu, double sigma) {
        return Math.exp(mu + sigma * RNG.nextGaussian());
    }

    private double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * Piecewise-linear ETH price approximation.
     * Sept 2020 ~$380  →  Dec 2020 ~$650  →  March 2021 ~$1,900
     */
    private double ethPriceAt(long ts) {
        long   mid   = 1_606_780_800L; // 2020-12-01
        if (ts <= mid) {
            double frac = (double)(ts - START_TS) / (mid - START_TS);
            return 380 + frac * 270;       // $380 → $650
        } else {
            double frac = (double)(ts - mid) / (END_TS - mid);
            return 650 + frac * 1_250;     // $650 → $1,900
        }
    }

    /** Approximate Ethereum block number (13 s/block) */
    private long timestampToBlock(long ts) {
        return 10_800_000L + (ts - START_TS) / 13;
    }

    /** Split a total amount into n random shares that sum to total */
    private double[] splitRandomly(double total, int n) {
        double[] cuts = new double[n + 1];
        cuts[0] = 0; cuts[n] = total;
        for (int i = 1; i < n; i++) cuts[i] = RNG.nextDouble() * total;
        Arrays.sort(cuts);
        double[] shares = new double[n];
        for (int i = 0; i < n; i++) shares[i] = cuts[i + 1] - cuts[i];
        return shares;
    }

    /** Generate a realistic-looking scam token symbol */
    private String scamSymbol() {
        String prefix = SCAM_PREFIXES[RNG.nextInt(SCAM_PREFIXES.length)];
        if (RNG.nextDouble() < 0.45) {
            String suffix = SCAM_SUFFIXES[RNG.nextInt(SCAM_SUFFIXES.length)];
            String s = prefix + suffix;
            return s.length() > 10 ? s.substring(0, 10) : s;
        }
        // e.g. MOON427, ELON831
        return prefix + (RNG.nextInt(900) + 100);
    }

    /** Pick a legitimate token symbol from the bank (cycles with numeric suffix) */
    private String legitSymbol() {
        String base = LEGIT_NAMES[legitNameIdx % LEGIT_NAMES.length];
        legitNameIdx++;
        // Add a suffix number after the first full cycle to avoid duplicates
        return legitNameIdx > LEGIT_NAMES.length
                ? base + (legitNameIdx / LEGIT_NAMES.length)
                : base;
    }

    /** "UNIFI" → "Unifi" */
    private String toLowerCamel(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.charAt(0) + s.substring(1).toLowerCase();
    }
}
