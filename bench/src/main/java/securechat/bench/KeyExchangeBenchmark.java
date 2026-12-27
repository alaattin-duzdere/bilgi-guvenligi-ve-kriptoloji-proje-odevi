package securechat.bench;

import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.kex.KeyExchangeFactory;
import securechat.framing.FrameProtocol;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;

import static securechat.constant.NetworkConstants.AES_KEY_SIZE_BYTES;

public final class KeyExchangeBenchmark {
    private static final int WARMUP_RUNS = 5;
    private static final int MEASURED_RUNS = 10;
    private static final double NANOS_PER_MILLISECOND = 1_000_000.0;
    private static final String BENCHMARK_CLIENT_ID = "client-1";
    private static final byte[] EMPTY_PAYLOAD = new byte[0];

    private static final Codec CODEC = new JavaSerializationCodec();
    private static final FrameProtocol FRAME_PROTOCOL = new LengthPrefixedFrameProtocol();

    public static void main(String[] args) throws Exception {
        System.out.printf("%-22s %22s %23s %18s %19s%n",
                "Yöntem",
                "Anahtar üretimi (ms)",
                "Anahtar değişimi (ms)",
                "Ham veri (byte)",
                "Ağ paketi (byte)");
        System.out.println("-".repeat(108));

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {
            for (int i = 0; i < WARMUP_RUNS; i++) {
                measure(method);
            }

            long totalGenerationNanos = 0;
            long totalExchangeNanos = 0;
            long totalRawBytes = 0;
            long totalFramedBytes = 0;

            for (int i = 0; i < MEASURED_RUNS; i++) {
                Measurement result = measure(method);
                totalGenerationNanos += result.generationNanos();
                totalExchangeNanos += result.exchangeNanos();
                totalRawBytes += result.rawPayloadBytes();
                totalFramedBytes += result.framedPacketBytes();
            }

            System.out.printf(Locale.ROOT, "%-22s %22.3f %23.3f %18d %19d%n",
                    method.getDisplayName(),
                    averageMillis(totalGenerationNanos),
                    averageMillis(totalExchangeNanos),
                    averageBytes(totalRawBytes),
                    averageBytes(totalFramedBytes));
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

        int rawPayloadBytes = serverPublicKey.length + clientPayload.length;
        int framedPacketBytes = measureFramedExchangeBytes(method, serverPublicKey, clientPayload);

        return new Measurement(
                generated - start,
                finished - generated,
                rawPayloadBytes,
                framedPacketBytes
        );
    }

    private static int measureFramedExchangeBytes(
            KeyExchangeMethod method,
            byte[] serverPublicKey,
            byte[] clientPayload
    ) throws IOException {
        Message init = kexMessage(
                MessageType.KEY_EXCHANGE_INIT,
                Identities.SERVER,
                BENCHMARK_CLIENT_ID,
                method,
                serverPublicKey
        );
        Message response = kexMessage(
                MessageType.KEY_EXCHANGE_RESPONSE,
                BENCHMARK_CLIENT_ID,
                Identities.SERVER,
                method,
                clientPayload
        );
        Message complete = kexMessage(
                MessageType.KEY_EXCHANGE_COMPLETE,
                Identities.SERVER,
                BENCHMARK_CLIENT_ID,
                method,
                EMPTY_PAYLOAD
        );

        return framedSize(init) + framedSize(response) + framedSize(complete);
    }

    private static Message kexMessage(
            MessageType type,
            String senderId,
            String receiverId,
            KeyExchangeMethod method,
            byte[] payload
    ) {
        Message message = new Message(type, CommunicationMode.SECURE, senderId, receiverId, payload);
        message.setKexMethod(method);
        return message;
    }

    private static int framedSize(Message message) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FRAME_PROTOCOL.write(out, CODEC.encode(message));
        return out.size();
    }

    private static double averageMillis(long totalNanos) {
        return totalNanos / (MEASURED_RUNS * NANOS_PER_MILLISECOND);
    }

    private static long averageBytes(long totalBytes) {
        return Math.round((double) totalBytes / MEASURED_RUNS);
    }

    private record Measurement(
            long generationNanos,
            long exchangeNanos,
            int rawPayloadBytes,
            int framedPacketBytes
    ) {
    }
}