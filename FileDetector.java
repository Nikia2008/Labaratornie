import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class MagicFileDetector {

    private static final int HEADER_SIZE = 4;
    private static final Map<String, byte[]> SIGNATURES = new LinkedHashMap<>();

    static {
        SIGNATURES.put("mp3",  new byte[]{'I', 'D', '3'});
        SIGNATURES.put("png",  new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        SIGNATURES.put("gif",  new byte[]{'G', 'I', 'F', '8'});
        SIGNATURES.put("jpg",  new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        SIGNATURES.put("pdf",  new byte[]{'%', 'P', 'D', 'F'});
        SIGNATURES.put("zip",  new byte[]{'P', 'K', 0x03, 0x04});
        SIGNATURES.put("wav",  new byte[]{'R', 'I', 'F', 'F'});
    }

    public static String detect(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            return "не файл";
        }

        byte[] header = new byte[HEADER_SIZE];
        int read;

        try (FileInputStream in = new FileInputStream(path.toFile())) {
            read = in.read(header);
        }

        if (read <= 0) {
            return "пустой";
        }

        for (Map.Entry<String, byte[]> entry : SIGNATURES.entrySet()) {
            byte[] signature = entry.getValue();
            if (read < signature.length) {
                continue;
            }
            if (startsWith(header, signature)) {
                return entry.getKey();
            }
        }

        return "неизвестно";
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    public static void main(String[] args) {
        Path[] samples = {
                Path.of("FileCopying", "100KBImage.jpg"),
                Path.of("Besomorph - Army.notmp3")
        };

        for (Path sample : samples) {
            try {
                System.out.printf("%-40s -> %s%n", sample, detect(sample));
            } catch (IOException e) {
                System.out.printf("%-40s -> ошибка: %s%n", sample, e.getMessage());
            }
        }
    }
}
