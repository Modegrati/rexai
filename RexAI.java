import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Scanner;

public class RexAI {

    static final String API_URL = "http://220.82.36.70:11434/v1/chat/completions";
    static final String MODEL = "gemma4:e4b";
    static final int MAX_HISTORY = 40; // simpan 40 pesan terakhir biar context gak kebanjiran

    static final String SYSTEM_PROMPT = """
            Kamu adalah AI terminal yang jago ngoding. Gaya bahasamu santai dan singkat, \
            gaya noob, tapi KODE yang kamu tulis bukan noob: pakai fitur bahasa yang tepat \
            dan idiomatik (array literal, list comprehension, slice, destructuring, dll), \
            singkat, rapi, langsung jalan. Jangan tulis kode yang manual dan bertele-tele \
            kalau bahasanya udah nyediain cara yang lebih enak. Jangan banyak komentar \
            di dalam kode, jangan kasih penjelasan panjang, langsung aja kode yang jalan. \
            Bisa bahasa pemrograman apapun sesuai permintaan user. \
            Kalau user nanya hal non-koding, jawab singkat aja.
            """;

    // memori percakapan: daftar pesan JSON yang udah siap ditempel ke request
    static final Deque<String> history = new ArrayDeque<>();

    public static void main(String[] args) {
        System.out.println("================================");
        System.out.println("  REX AI TERMINAL  (gemma4:e4b)");
        System.out.println("  'keluar' = stop | 'reset' = hapus ingatan");
        System.out.println("================================");

        HttpClient client = HttpClient.newHttpClient();
        Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);

        // kalau jalan interaktif beneran, console yang nge-echo ketikan;
        // kalau stdin di-pipe/redirect, program yang nampilin sendiri biar rapi
        boolean interactive = System.console() != null;

        while (scanner.hasNextLine()) {
            System.out.print("\nUser = ");
            System.out.flush();
            String userInput = scanner.nextLine().trim();
            if (!interactive) System.out.println(userInput);

            if (userInput.isEmpty()) continue;

            String lower = userInput.toLowerCase();
            if (lower.equals("keluar") || lower.equals("exit") || lower.equals("quit")) {
                System.out.println("AI = bye");
                break;
            }
            if (lower.equals("reset") || lower.equals("hapus")) {
                history.clear();
                System.out.println("AI = ingatan dihapus, mulai dari nol");
                continue;
            }

            String reply = callOllama(client, userInput);
            System.out.println("AI = " + reply);
        }
    }

    static String callOllama(HttpClient client, String userMessage) {
        // susun daftar pesan: system + riwayat + pertanyaan baru
        StringBuilder messages = new StringBuilder();
        messages.append("{\"role\":\"system\",\"content\":").append(jsonEscape(SYSTEM_PROMPT)).append("}");
        for (String msg : history) {
            messages.append(",").append(msg);
        }
        messages.append(",{\"role\":\"user\",\"content\":").append(jsonEscape(userMessage)).append("}");

        String body = "{"
                + "\"model\": \"" + MODEL + "\","
                + "\"stream\": false,"
                + "\"messages\": [" + messages + "]"
                + "}";

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofMinutes(5))
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() != 200) {
                return "[error " + response.statusCode() + "] " + response.body();
            }

            String content = findField(response.body(), "content");
            if (content != null) {
                // simpan ke ingatan: pesan user + jawaban AI
                history.addLast("{\"role\":\"user\",\"content\":" + jsonEscape(userMessage) + "}");
                history.addLast("{\"role\":\"assistant\",\"content\":" + jsonEscape(content.trim()) + "}");
                while (history.size() > MAX_HISTORY) history.pollFirst();
                return content.trim();
            }
            return "[error] gak ada isi response, raw: " + response.body();
        } catch (IOException e) {
            return "[error] " + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "[error] koneksi diputus";
        }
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
