package securechat.bench;

import securechat.constant.NetworkConstants;
import securechat.crypto.AesCipher;
import securechat.crypto.aes.library.LibraryAesCipher;
import securechat.crypto.aes.manual.ManualAesCipher;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Random;

public final class AesBenchmark {
    private static final int WARMUP_RUNS = 5;
    private static final int MEASURED_RUNS = 10;
    private static final double NANOS_PER_MILLISECOND = 1_000_000.0;

    private static final TestCase[] TEST_CASES = {
            new TestCase("16 B (1 blok)", 16),
            new TestCase("1 KB (metin)", 1024),
            new TestCase("16 KB (PDF parçası)", NetworkConstants.DEFAULT_CHUNK_SIZE_BYTES),
            new TestCase("1 MB (dosya)", 1024 * 1024)
    };

    public static void main(String[] args) throws Exception {
        AesCipher manual = new ManualAesCipher();
        AesCipher library = new LibraryAesCipher();

        printKnownInputComparison(manual, library);
        System.out.println();
        printTimingTable(manual, library);
    }

    private static void printKnownInputComparison(AesCipher manual, AesCipher library) throws Exception {
        HexFormat hex = HexFormat.of();
        byte[] key = hex.parseHex("000102030405060708090a0b0c0d0e0f");
        byte[] iv = hex.parseHex("a0a1a2a3a4a5a6a7a8a9aaab");
        String sampleText = "Guvenli Haberlesme - AES-128-GCM";
        byte[] plaintext = sampleText.getBytes(StandardCharsets.UTF_8);

        byte[] manualOut = manual.encrypt(plaintext, key, iv);
        byte[] libraryOut = library.encrypt(plaintext, key, iv);

        if (!Arrays.equals(manualOut, libraryOut)) {
            throw new IllegalStateException("Manuel ve kütüphaneli AES çıktıları eşleşmedi");
        }

        System.out.println("=== Aynı Girdi İçin AES-128-GCM Çıktı Karşılaştırması ===");
        System.out.println("Açık metin       : " + sampleText + " (" + plaintext.length + " byte)");
        System.out.println("Anahtar (Hex)    : " + hex.formatHex(key));
        System.out.println("IV (Hex)         : " + hex.formatHex(iv));
        System.out.println("Manuel çıktı     : " + hex.formatHex(manualOut));
        System.out.println("Kütüphane çıktı  : " + hex.formatHex(libraryOut));
        System.out.println("Doğrulama sonucu : BİREBİR AYNI (" + manualOut.length + " byte = "
                + plaintext.length + " B şifreli veri + " + NetworkConstants.AES_TAG_SIZE_BYTES + " B GCM etiketi)");
    }

    private static void printTimingTable(AesCipher manual, AesCipher library) throws Exception {
        System.out.println("=== AES-128-GCM Performans Karşılaştırması (5 Warmup + 10 Ölçüm Ortalaması) ===");
        System.out.printf("%-22s %22s %18s %25s %21s%n",
                "Veri boyutu",
                "Manuel şifreleme (ms)",
                "Manuel çözme (ms)",
                "Kütüphane şifreleme (ms)",
                "Kütüphane çözme (ms)");
        System.out.println("-".repeat(112));

        Random random = new Random(42);
        byte[] key = new byte[NetworkConstants.AES_KEY_SIZE_BYTES];
        byte[] iv = new byte[NetworkConstants.AES_IV_SIZE_BYTES];

        for (TestCase testCase : TEST_CASES) {
            byte[] data = new byte[testCase.sizeBytes()];
            random.nextBytes(data);
            random.nextBytes(key);
            random.nextBytes(iv);

            for (int i = 0; i < WARMUP_RUNS; i++) {
                measure(manual, library, data, key, iv);
            }

            long totalManualEncrypt = 0;
            long totalManualDecrypt = 0;
            long totalLibraryEncrypt = 0;
            long totalLibraryDecrypt = 0;

            for (int i = 0; i < MEASURED_RUNS; i++) {
                Measurement result = measure(manual, library, data, key, iv);
                totalManualEncrypt += result.manualEncryptNanos();
                totalManualDecrypt += result.manualDecryptNanos();
                totalLibraryEncrypt += result.libraryEncryptNanos();
                totalLibraryDecrypt += result.libraryDecryptNanos();
            }

            System.out.printf(Locale.ROOT, "%-22s %22.3f %18.3f %25.3f %21.3f%n",
                    testCase.label(),
                    averageMillis(totalManualEncrypt),
                    averageMillis(totalManualDecrypt),
                    averageMillis(totalLibraryEncrypt),
                    averageMillis(totalLibraryDecrypt));
        }
    }

    private static Measurement measure(
            AesCipher manual,
            AesCipher library,
            byte[] plaintext,
            byte[] key,
            byte[] iv
    ) throws Exception {
        long t0 = System.nanoTime();
        byte[] manualCiphertext = manual.encrypt(plaintext, key, iv);
        long t1 = System.nanoTime();
        byte[] manualPlaintext = manual.decrypt(manualCiphertext, key, iv);
        long t2 = System.nanoTime();

        long t3 = System.nanoTime();
        byte[] libraryCiphertext = library.encrypt(plaintext, key, iv);
        long t4 = System.nanoTime();
        byte[] libraryPlaintext = library.decrypt(libraryCiphertext, key, iv);
        long t5 = System.nanoTime();

        if (!Arrays.equals(manualCiphertext, libraryCiphertext)
                || !Arrays.equals(plaintext, manualPlaintext)
                || !Arrays.equals(plaintext, libraryPlaintext)) {
            throw new IllegalStateException("AES doğrulama hatası");
        }

        return new Measurement(t1 - t0, t2 - t1, t4 - t3, t5 - t4);
    }

    private static double averageMillis(long totalNanos) {
        return totalNanos / (MEASURED_RUNS * NANOS_PER_MILLISECOND);
    }

    private record TestCase(String label, int sizeBytes) {
    }

    private record Measurement(
            long manualEncryptNanos,
            long manualDecryptNanos,
            long libraryEncryptNanos ,
            long libraryDecryptNanos
    ) {
    }
}