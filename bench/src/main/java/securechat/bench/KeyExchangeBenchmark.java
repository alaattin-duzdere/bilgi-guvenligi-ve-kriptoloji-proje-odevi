package securechat.bench;

import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.kex.KeyExchangeFactory;

import java.util.Arrays;
import java.util.Locale;

import static securechat.constant.NetworkConstants.AES_KEY_SIZE_BYTES;

public final class KeyExchangeBenchmark {
    private static final int WARMUP_RUNS = 5;
    private static final int MEASURED_RUNS = 10;
    private static final double NANOS_PER_MILLISECOND = 1_000_000.0;

    public static void main(String[] args) throws Exception {
        System.out.printf("%-22s %23s %24s%n",
                "Yöntem", "Anahtar üretimi (ms)", "Anahtar değişimi (ms)");

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {
            for (int i = 0; i < WARMUP_RUNS; i++) {
                measure(method);
            }

            long totalGenerationNanos = 0;
            long totalExchangeNanos = 0;
            for (int i = 0; i < MEASURED_RUNS; i++) {
                Measurement result = measure(method);
                totalGenerationNanos += result.generationNanos();
                totalExchangeNanos += result.exchangeNanos();
            }

            System.out.printf(Locale.ROOT, "%-22s %23.3f %24.3f%n",
                    method.getDisplayName(),
                    averageMillis(totalGenerationNanos),
                    averageMillis(totalExchangeNanos));
        }
    }

    private static Measurement measure(KeyExchangeMethod method) throws Exception {
        KeyExchange server = KeyExchangeFactory.create(method);
        KeyExchange client = KeyExchangeFactory.create(method);

        long start = System.nanoTime();
        byte[] serverPublicKey = server.serverGeneratePublicKey();
        long generated = System.nanoTime();

        byte[] clientPayload = client.clientInitiate(serverPublicKey);
        byte[] serverKey = server.serverDeriveKey(clientPayload);
        long finished = System.nanoTime();

        if (serverKey == null || serverKey.length != AES_KEY_SIZE_BYTES
                || !Arrays.equals(serverKey, client.getClientSharedKey())) {
            throw new IllegalStateException("Oturum anahtarı doğrulanamadı (" + method.getDisplayName() + ")");
        }

        return new Measurement(generated - start, finished - generated);
    }

    private static double averageMillis(long totalNanos) {
        return totalNanos / (MEASURED_RUNS * NANOS_PER_MILLISECOND);
    }

    private record Measurement(long generationNanos, long exchangeNanos) {
    }
}