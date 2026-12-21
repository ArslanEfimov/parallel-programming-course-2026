import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class StudentWorker {

    private record Order(
            String id,
            String category,
            long amount,
            String status
    ) {}


    static int partition(String category, int partitions) {
        return Math.floorMod(category.hashCode(), partitions);
    }

    static void map(Broker.Chunk chunk, int partitions, int level, Broker broker) throws Exception {

        Map<String, Long> localTotals = new HashMap<>();

        for (String row : chunk.rows()) {
            Order order = parseOrder(row);

            if (order == null) {
                broker.dlq(row);
                continue;
            }

            if (!order.status.equals("PAID")) {
                continue;
            }

            if (level == 1) {
                int part = partition(order.category, partitions);
                broker.append(part, order.id, order.category, order.amount);
            } else {
                localTotals.merge(order.category, order.amount, Long::sum);
            }
        }

        if (level >= 2) {
            for (Map.Entry<String, Long> entry : localTotals.entrySet()) {
                String category = entry.getKey();
                long total = entry.getValue();

                int part = partition(category, partitions);
                String key = chunk.id() + ":" + category;

                broker.append(part, key, category, total);
            }
        }

        broker.ack(chunk.tag());
    }

    static void reduce(int partition, int level, Broker broker) throws Exception {
        Map<String, Long> totals = new HashMap<>();
        Set<String> seenKeys = new HashSet<>();

        int offset = broker.offset(partition);

        while (true) {
            Broker.Batch batch = broker.read(partition, offset, 64);

            if (batch.state() == Broker.State.WAIT) {
                Thread.sleep(5);
                continue;
            }

            if (batch.state() == Broker.State.EOF) {
                break;
            }

            for (Broker.Record record : batch.records()) {

                if (level < 4 || seenKeys.add(record.key())) {
                    totals.merge(record.category(), record.value(), Long::sum);
                }

                offset = record.offset() + 1;
            }

            broker.commit(partition, offset);
        }

        for (Map.Entry<String, Long> entry : totals.entrySet()) {
            if (entry.getValue() != 0) {
                broker.result(partition, entry.getKey(), entry.getValue());
            }
        }
    }

    private static Order parseOrder(String row) {
        String[] fields = row.split(",", -1);

        if (fields.length != 4) {
            return null;
        }

        String id = fields[0];
        String category = fields[1];
        String amountStr = fields[2];
        String status = fields[3];

        if (id.isBlank() || category.isBlank()) {
            return null;
        }

        if (!status.equals("PAID") && !status.equals("PENDING") && !status.equals("CANCELLED")) {
            return null;
        }

        if (!amountStr.matches("[0-9]+")) {
            return null;
        }

        try {
            long amount = Long.parseLong(amountStr);

            return new Order(id, category, amount, status);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
