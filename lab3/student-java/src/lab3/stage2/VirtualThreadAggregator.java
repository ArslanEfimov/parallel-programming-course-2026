package lab3.stage2;

import lab3.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class VirtualThreadAggregator extends AbstractAggregator{

    private final ExecutorService executor;

    public VirtualThreadAggregator(Kit kit) {
        super(kit);
        executor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @Override
    public CompletableFuture<Answer> search(Search s) {
        long deadlineNanos = s.deadlineNanos() - TimeUnit.MILLISECONDS.toNanos(20);

        SearchContext context = new SearchContext(s, deadlineNanos);
        List<CompletableFuture<Void>> tasks = new ArrayList<>();

        for (PriceKey key : collectPriceKeys(s)) {
            CompletableFuture<Void> task = CompletableFuture.runAsync(() -> {
                try {
                    PriceResult result = requestPriceWithRetry(
                            s,
                            key,
                            context.deadlineNanos()
                    );

                    context.recordPrice(key, result);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, executor);

            tasks.add(task);
        }

        CompletableFuture.allOf(
                        tasks.toArray(CompletableFuture<?>[]::new)
                )
                .thenApply(ignored -> buildAnswer(
                        context.search(),
                        context.prices()
                ))
                .whenComplete((answer, error) -> {
                    if (error == null) {
                        context.answer().complete(answer);
                    } else {
                        context.answer().completeExceptionally(error);
                    }
                });

        return context.answer();
    }

    @Override
    public void close() throws Exception {
        executor.close();
    }
}
