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
public class a{
    private static final String b="src\\links.txt";
    public static void main(String[]c){
        String File=c.length>0?c[0]:b;
        List<String>d=new ArrayList<>();
        try{
            for(String e:Files.readAllLines(Paths.get(File),StandardCharsets.UTF_8)){
                if(!e.trim().isEmpty()){
                    d.add(e.trim());
                    }
                }
            } catch(IOException f){
            System.err.println("Не удалось прочитать файл '"+File+"': "+f.getMessage());
            return;
            }
        if(d.size()<2){
            System.err.println("В файле должно быть 2 строки: <ссылка> <путь> (картинка, затем mp3).");
            return;
            }
        String[]g=h(d.get(0));
        String[]i=h(d.get(1));
        if(g==null||i==null){
            return;
            }
        boolean[]j=new boolean[2];
        Thread k=new Thread(
        ()->j[0]=l(g[0],g[1],"Изображение"),"image-downloader");
        Thread m=new Thread(
        ()->j[1]=l(i[0],i[1],"MP3"),"audio-downloader");
        k.start();
        m.start();
        try{
            k.join();
            m.join();
            } catch(InterruptedException f){
            System.err.println("Ожидание скачивания было прервано");
            Thread.currentThread().interrupt();
            return;
            }
        if(j[1]){
            n(i[1]);
            } else{
            System.err.println("Воспроизведение невозможно: mp3-файл не скачан.");
            }
        }
    private static boolean l(String o,String p,String q){
        System.out.println(q+": подождите, идет скачивание в "+p);
        try{
            long r=s(o,p);
            System.out.printf("%s: скачивание успешно завершено за %d мс -> %s%n",q,r,p);
            return true;
            } catch(IOException f){
            System.err.println(q+": ошибка при скачивании ("+o+"): "+f.getMessage());
            return false;
            } catch(RuntimeException f){
            System.err.println(q+": непредвиденная ошибка: "+f);
            return false;
            }
        }
    private static String[]h(String e){
        String[]t=e.split("\\s+",2);
        if(t.length<2||t[0].isEmpty()||t[1].trim().isEmpty()){
            System.err.println("Некорректная строка (ожидается '<ссылка> <путь>'): "+e);
            return null;
            }
        return new String[]{t[0],t[1].trim()};
        }
    public static long s(final String o,final String p)throws IOException{
        long u=System.currentTimeMillis();
        File v=new File(p);
        File w=v.getParentFile();
        if(w!=null&&!w.exists()&&!w.mkdirs()){
            throw new IOException("Не удалось создать папку: "+w);
            }
        URLConnection x=new URL(o).openConnection();
        x.setConnectTimeout(10_000);
        x.setReadTimeout(20_000);
        x.setRequestProperty("User-Agent","Mozilla/5.0");
        try(BufferedInputStream y=new BufferedInputStream(x.getInputStream());
        FileOutputStream z=new FileOutputStream(v)){
            final byte[]A=new byte[8192];
            int B;
            while((B=y.read(A,0,A.length))!=-1){
                z.write(A,0,B);
                }
            }
        return System.currentTimeMillis()-u;
        }
    private static void n(String p){
        File C=new File(p);
        if(!C.isFile()){
            System.err.println("Файл для воспроизведения не найден: "+p);
            return;
            }
        System.out.println("Воспроизведение: "+p);
        try(FileInputStream D=new FileInputStream(C);
        BufferedInputStream E=new BufferedInputStream(D)){
            Player F=new Player(E);
            F.play();
            F.close();
            System.out.println("Воспроизведение завершено.");
            } catch(IOException f){
            System.err.println("Ошибка чтения mp3-файла: "+f.getMessage());
            } catch(JavaLayerException f){
            System.err.println("Ошибка декодирования mp3 (файл повреждён или это не mp3): "+f.getMessage());
            } catch(RuntimeException f){
            System.err.println("Нет доступа к звуковому устройству: "+f);
            }
        }
    }
