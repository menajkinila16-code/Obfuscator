import javazoom.jl.decoder.JavaLayerException;
import javazoom.jl.player.Player;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
public class Main {
    private static final String TASK_FILE = "src\\links.txt";
    public static void main(String[] args) {
        String File = args.length > 0 ? args[0] : TASK_FILE;
        List<String> lines = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(Paths.get(File), StandardCharsets.UTF_8)) {
                if (!line.trim().isEmpty()) {
                    lines.add(line.trim());
                }
            }
        } catch (IOException ex) {
            System.err.println("Не удалось прочитать файл '" + File + "': " + ex.getMessage());
            return;
        }
        if (lines.size() < 2) {
            System.err.println("В файле должно быть 2 строки: <ссылка> <путь> (картинка, затем mp3).");
            return;
        }
        String[] image = parseLine(lines.get(0));
        String[] audio = parseLine(lines.get(1));
        if (image == null || audio == null) {
            return;
        }
        boolean[] ok = new boolean[2];

        Thread imageThread = new Thread(
                () -> ok[0] = download(image[0], image[1], "Изображение"), "image-downloader");
        Thread audioThread = new Thread(
                () -> ok[1] = download(audio[0], audio[1], "MP3"), "audio-downloader");

        imageThread.start();
        audioThread.start();

        try {
            imageThread.join();
            audioThread.join();
        } catch (InterruptedException ex) {
            System.err.println("Ожидание скачивания было прервано");
            Thread.currentThread().interrupt();
            return;
        }


        if (ok[1]) {
            playMp3(audio[1]);
        } else {
            System.err.println("Воспроизведение невозможно: mp3-файл не скачан.");
        }
    }


    private static boolean download(String urlString, String filePath, String label) {
        System.out.println(label + ": подождите, идет скачивание в " + filePath);
        try {
            long durationMs = downloadFile(urlString, filePath);
            System.out.printf("%s: скачивание успешно завершено за %d мс -> %s%n", label, durationMs, filePath);
            return true;
        } catch (IOException ex) {
            System.err.println(label + ": ошибка при скачивании (" + urlString + "): " + ex.getMessage());
            return false;
        } catch (RuntimeException ex) {
            System.err.println(label + ": непредвиденная ошибка: " + ex);
            return false;
        }
    }
    private static String[] parseLine(String line) {

        String[] parts = line.split("\\s+", 2);
        if (parts.length < 2 || parts[0].isEmpty() || parts[1].trim().isEmpty()) {
            System.err.println("Некорректная строка (ожидается '<ссылка> <путь>'): " + line);
            return null;
        }
        return new String[]{parts[0], parts[1].trim()};
    }



    public static long downloadFile(final String urlString, final String filePath) throws IOException {
        long startTime = System.currentTimeMillis();

        File targetFile = new File(filePath);
        File parentDir = targetFile.getParentFile();
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            throw new IOException("Не удалось создать папку: " + parentDir);
        }

        URLConnection connection = new URL(urlString).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(20_000);
        connection.setRequestProperty("User-Agent", "Mozilla/5.0");


        try (BufferedInputStream in = new BufferedInputStream(connection.getInputStream());
             FileOutputStream fout = new FileOutputStream(targetFile)) {

            final byte[] data = new byte[8192];
            int count;
            while ((count = in.read(data, 0, data.length)) != -1) {
                fout.write(data, 0, count);
            }
        }
        return System.currentTimeMillis() - startTime;
    }
    private static void playMp3(String filePath) {
        File file = new File(filePath);
        if (!file.isFile()) {
            System.err.println("Файл для воспроизведения не найден: " + filePath);
            return;
        }
        System.out.println("Воспроизведение: " + filePath);
        try (FileInputStream fis = new FileInputStream(file);
             BufferedInputStream bis = new BufferedInputStream(fis)) {
            Player player = new Player(bis);
            player.play();
            player.close();
            System.out.println("Воспроизведение завершено.");
        } catch (IOException ex) {
            System.err.println("Ошибка чтения mp3-файла: " + ex.getMessage());
        } catch (JavaLayerException ex) {
            System.err.println("Ошибка декодирования mp3 (файл повреждён или это не mp3): " + ex.getMessage());
        } catch (RuntimeException ex) {
            System.err.println("Нет доступа к звуковому устройству: " + ex);
        }
    }
}
