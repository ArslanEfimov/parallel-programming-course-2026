package lab3.stage2;

import lab3.Answer;
import lab3.PriceKey;
import lab3.PriceResult;
import lab3.Search;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public record SearchContext(
        Search search,
        long deadlineNanos,
        Map<PriceKey, PriceResult> prices,
        CompletableFuture<Answer> answer
) {

    SearchContext(Search search, long deadlineNanos){
        this (
                search,
                deadlineNanos,
                new ConcurrentHashMap<>(),
                new CompletableFuture<>()
        );
    }

    void recordPrice(PriceKey key, PriceResult priceResult){
        prices.put(key, priceResult);
    }
}
