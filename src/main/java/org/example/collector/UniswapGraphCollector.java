package org.example.collector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.LiquidityEvent;
import org.example.model.PairInfo;
import org.example.model.SwapEvent;
import org.example.model.TokenInfo;
import org.example.util.HttpUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Collects Uniswap V2 data via The Graph hosted subgraph.
 *
 * Endpoint: https://api.thegraph.com/subgraphs/name/uniswap/uniswap-v2
 *
 * The Graph uses GraphQL; we send POST requests with a {"query": "..."} body
 * and paginate using skip/first parameters (max 1000 per page).
 */
public class UniswapGraphCollector {

    private static final String ENDPOINT =
            "https://gateway.thegraph.com/api/a29712770a7b86464374d37379d1194d/subgraphs/id/A3Np3RQbaBA6oKJgiwDJeo5T3zrYAy228QyDMEuNUR32";

    private static final int PAGE_SIZE = 1000;

    private final ObjectMapper mapper = new ObjectMapper();

    // -------------------------------------------------------------------------
    // Pairs
    // -------------------------------------------------------------------------

    /**
     * Fetch Uniswap V2 pairs created after a given Unix timestamp, paginated.
     *
     * @param afterTimestamp  Unix timestamp (seconds) to filter pairs created after this time
     * @param maxPairs        maximum number of pairs to return (0 = no limit)
     * @return list of PairInfo
     */
    public List<PairInfo> fetchPairs(long afterTimestamp, int maxPairs) throws IOException {
        List<PairInfo> result = new ArrayList<>();
        long lastTimestamp = afterTimestamp;
        String lastId = "";

        System.out.println("[Collector] Fetching pairs created after timestamp " + afterTimestamp);

        while (true) {
            String query = buildPairsQuery(lastTimestamp, lastId, PAGE_SIZE);
            String response = sendQuery(query);
            List<PairInfo> page = parsePairs(response);

            if (page.isEmpty()) break;

            result.addAll(page);
            System.out.printf("[Collector] Fetched %d pairs (total so far: %d)%n",
                    page.size(), result.size());

            if (maxPairs > 0 && result.size() >= maxPairs) break;

            // Move cursor forward using the last item's createdAtTimestamp + id
            PairInfo last = page.get(page.size() - 1);
            lastTimestamp = last.getCreatedAtTimestamp();
            lastId = last.getId();

            if (page.size() < PAGE_SIZE) break; // last page
        }

        return result;
    }

    private String buildPairsQuery(long afterTimestamp, String afterId, int pageSize) {
        // Use cursor-based pagination: filter by timestamp >= last, then skip already-seen id
        String idFilter = afterId.isEmpty() ? "" : String.format(", id_gt: \"%s\"", afterId);
        return String.format(
                "{\"query\": \"{ pairs(first: %d, orderBy: createdAtTimestamp, orderDirection: asc, " +
                "where: {createdAtTimestamp_gte: %d%s}) { " +
                "id createdAtTimestamp createdAtBlockNumber reserveUSD volumeUSD txCount " +
                "reserve0 reserve1 " +
                "token0 { id symbol name pairCount tradeVolumeUSD totalLiquidityUSD txCount } " +
                "token1 { id symbol name pairCount tradeVolumeUSD totalLiquidityUSD txCount } " +
                "} }\"}",
                pageSize, afterTimestamp, idFilter);
    }

    private List<PairInfo> parsePairs(String json) throws IOException {
        List<PairInfo> pairs = new ArrayList<>();
        JsonNode root = mapper.readTree(json);
        JsonNode data = root.path("data").path("pairs");

        for (JsonNode node : data) {
            PairInfo pair = new PairInfo();
            pair.setId(node.path("id").asText());
            pair.setCreatedAtTimestamp(node.path("createdAtTimestamp").asLong());
            pair.setCreatedAtBlockNumber(node.path("createdAtBlockNumber").asLong());
            pair.setReserveUSD(parseDouble(node.path("reserveUSD")));
            pair.setVolumeUSD(parseDouble(node.path("volumeUSD")));
            pair.setTxCount(node.path("txCount").asLong());
            pair.setReserve0(parseDouble(node.path("reserve0")));
            pair.setReserve1(parseDouble(node.path("reserve1")));
            pair.setToken0(parseToken(node.path("token0")));
            pair.setToken1(parseToken(node.path("token1")));
            pairs.add(pair);
        }
        return pairs;
    }

    // -------------------------------------------------------------------------
    // Liquidity Events (Mints and Burns)
    // -------------------------------------------------------------------------

    /**
     * Fetch all Mint events for a specific pair.
     */
    public List<LiquidityEvent> fetchMints(String pairId) throws IOException {
        return fetchLiquidityEvents(pairId, "mints", LiquidityEvent.EventType.MINT);
    }

    /**
     * Fetch all Burn events for a specific pair.
     */
    public List<LiquidityEvent> fetchBurns(String pairId) throws IOException {
        return fetchLiquidityEvents(pairId, "burns", LiquidityEvent.EventType.BURN);
    }

    private List<LiquidityEvent> fetchLiquidityEvents(String pairId, String eventField,
            LiquidityEvent.EventType type) throws IOException {
        List<LiquidityEvent> result = new ArrayList<>();
        int skip = 0;

        while (true) {
            String query = buildLiquidityEventQuery(pairId, eventField, skip, PAGE_SIZE);
            String response = sendQuery(query);
            List<LiquidityEvent> page = parseLiquidityEvents(response, eventField, type, pairId);

            if (page.isEmpty()) break;
            result.addAll(page);
            if (page.size() < PAGE_SIZE) break;
            skip += PAGE_SIZE;
        }

        return result;
    }

    private String buildLiquidityEventQuery(String pairId, String field, int skip, int first) {
        return String.format(
                "{\"query\": \"{ pair(id: \\\"%s\\\") { %s(first: %d, skip: %d, " +
                "orderBy: timestamp, orderDirection: asc) { " +
                "id timestamp sender amount0 amount1 amountUSD liquidity } } }\"}",
                pairId.toLowerCase(), field, first, skip);
    }

    private List<LiquidityEvent> parseLiquidityEvents(String json, String field,
            LiquidityEvent.EventType type, String pairId) throws IOException {
        List<LiquidityEvent> events = new ArrayList<>();
        JsonNode root = mapper.readTree(json);
        JsonNode data = root.path("data").path("pair").path(field);

        for (JsonNode node : data) {
            LiquidityEvent e = new LiquidityEvent();
            e.setId(node.path("id").asText());
            e.setEventType(type);
            e.setTimestamp(node.path("timestamp").asLong());
            e.setSender(node.path("sender").asText());
            e.setAmount0(parseDouble(node.path("amount0")));
            e.setAmount1(parseDouble(node.path("amount1")));
            e.setAmountUSD(parseDouble(node.path("amountUSD")));
            e.setLiquidity(parseDouble(node.path("liquidity")));
            e.setPairId(pairId);
            events.add(e);
        }
        return events;
    }

    // -------------------------------------------------------------------------
    // Swap Events
    // -------------------------------------------------------------------------

    /**
     * Fetch swap events for a specific pair.
     *
     * @param pairId  pair contract address
     * @param maxSwaps maximum number of swaps to fetch (0 = no limit, up to pagination cap)
     */
    public List<SwapEvent> fetchSwaps(String pairId, int maxSwaps) throws IOException {
        List<SwapEvent> result = new ArrayList<>();
        int skip = 0;

        while (true) {
            String query = buildSwapsQuery(pairId, skip, PAGE_SIZE);
            String response = sendQuery(query);
            List<SwapEvent> page = parseSwaps(response, pairId);

            if (page.isEmpty()) break;
            result.addAll(page);
            if (maxSwaps > 0 && result.size() >= maxSwaps) break;
            if (page.size() < PAGE_SIZE) break;
            skip += PAGE_SIZE;
        }

        return result;
    }

    private String buildSwapsQuery(String pairId, int skip, int first) {
        return String.format(
                "{\"query\": \"{ swaps(first: %d, skip: %d, orderBy: timestamp, orderDirection: asc, " +
                "where: {pair: \\\"%s\\\"}) { " +
                "id timestamp sender to amount0In amount1In amount0Out amount1Out amountUSD } }\"}",
                first, skip, pairId.toLowerCase());
    }

    private List<SwapEvent> parseSwaps(String json, String pairId) throws IOException {
        List<SwapEvent> events = new ArrayList<>();
        JsonNode root = mapper.readTree(json);
        JsonNode data = root.path("data").path("swaps");

        for (JsonNode node : data) {
            SwapEvent e = new SwapEvent();
            e.setId(node.path("id").asText());
            e.setTimestamp(node.path("timestamp").asLong());
            e.setSender(node.path("sender").asText());
            e.setTo(node.path("to").asText());
            e.setAmount0In(parseDouble(node.path("amount0In")));
            e.setAmount1In(parseDouble(node.path("amount1In")));
            e.setAmount0Out(parseDouble(node.path("amount0Out")));
            e.setAmount1Out(parseDouble(node.path("amount1Out")));
            e.setAmountUSD(parseDouble(node.path("amountUSD")));
            e.setPairId(pairId);
            events.add(e);
        }
        return events;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private String sendQuery(String graphqlBody) throws IOException {
        return HttpUtil.post(ENDPOINT, graphqlBody);
    }

    private TokenInfo parseToken(JsonNode node) {
        if (node.isMissingNode()) return null;
        TokenInfo t = new TokenInfo();
        t.setId(node.path("id").asText());
        t.setSymbol(node.path("symbol").asText());
        t.setName(node.path("name").asText());
        t.setPairCount(node.path("pairCount").asInt());
        t.setTradeVolumeUSD(parseDouble(node.path("tradeVolumeUSD")));
        t.setTotalLiquidityUSD(parseDouble(node.path("totalLiquidityUSD")));
        t.setTxCount(node.path("txCount").asLong());
        return t;
    }

    private double parseDouble(JsonNode node) {
        if (node.isMissingNode() || node.isNull()) return 0.0;
        try {
            return Double.parseDouble(node.asText("0"));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
