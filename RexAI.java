import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class RexAI {

    static final String API_URL = "http://220.82.36.70:11434/v1/chat/completions";
    static final String MODEL = "gemma4:e4b";

    static final String SYSTEM_PROMPT = """
            Kamu adalah AI terminal yang sangat jago ngoding. Gaya kamu: noob di kata-kata \
            tapi hasilnya menakjubkan. Jangan banyak gaya, jangan banyak basa-basi, jangan \
            kasih penjelasan panjang. Langsung keluarin kode yang jalan dan sesuai sama \
            yang user minta. Bisa bahasa pemrograman apapun. Kalau user nanya hal non-koding, \
            jawab singkat aja. Format jawaban harus simple, tidak perlu markdown berlebihan.
            """;

    public static void main(String[] args) {
        System.out.println("================================");
        System.out.println("  REX AI TERMINAL  (gemma4:e4b)");
        System.out.println("  ketik 'keluar' buat stop");
        System.out.println("================================");

        HttpClient client = HttpClient.newHttpClient();
        Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);

        while (scanner.hasNextLine()) {
            System.out.print("\nUser = ");
            String userInput = scanner.nextLine().trim();

            if (userInput.isEmpty()) continue;
            if (userInput.equalsIgnoreCase("keluar") || userInput.equalsIgnoreCase("exit")) {
                System.out.println("AI = bye");
                break;
            }

            String reply = callOllama(client, userInput);
            System.out.println("AI = " + reply);
        }
    }

    static String callOllama(HttpClient client, String userMessage) {
        String body = "{"
                + "\"model\": \"" + MODEL + "\","
                + "\"stream\": false,"
                + "\"messages\": ["
                +   "{\"role\": \"system\", \"content\": " + jsonEscape(SYSTEM_PROMPT) + "},"
                +   "{\"role\": \"user\", \"content\": " + jsonEscape(userMessage) + "}"
                + "]}";

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .timeout(java.time.Duration.ofMinutes(5))
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() != 200) {
                return "[error " + response.statusCode() + "] " + response.body();
            }

            return parseOpenAIResponse(response.body());
        } catch (IOException e) {
            return "[error] " + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "[error] koneksi diputus";
        }
    }

    // parsing JSON manual, gak perlu library luar
    static String parseOpenAIResponse(String json) {
        String content = findField(json, "content");

        if (content != null) {
            return content.trim();
        }
        return "[error] gak ada isi response, raw: " + json;
    }

    // ambil nilai string dari field "xxx": "..." dengan dukungan escape \"
    static String findField(String json, String field) {
        String key = "\"" + field + "\":";
        int idx = json.indexOf(key);
        if (idx < 0) return null;

        int start = json.indexOf('"', idx + key.length());
        if (start < 0) return null;

        StringBuilder val = new StringBuilder();
        boolean escaped = false;
        for (int i = start + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escaped) {
                switch (c) {
                    case 'n' -> val.append('\n');
                    case 't' -> val.append('\t');
                    case 'r' -> val.append('\r');
                    case '"' -> val.append('"');
                    case '\\' -> val.append('\\');
                    case '/' -> val.append('/');
                    case 'u' -> {
                        if (i + 4 < json.length()) {
                            String hex = json.substring(i + 1, i + 5);
                            try {
                                val.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                val.append(c);
                            }
                            i += 4;
                        }
                        escaped = false;
                        continue;
                    }
                    default -> val.append(c);
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            } else {
                val.append(c);
            }
        }
        return val.toString();
    }

    static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }
}