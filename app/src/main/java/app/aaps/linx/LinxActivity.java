// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

@SuppressLint({"MissingPermission","SetTextI18n"})
public final class LinxActivity extends Activity {
    private final Map<String,String> found=new LinkedHashMap<>();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private BluetoothLeScanner scanner;
    private ScanCallback session;
    private String selected;
    private LinxFrame.Stream stream;
    private TextView status, reading, details;
    private Button start;
    private LinearLayout list;
    private long started;
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private GradientDrawable card(int color) {
        GradientDrawable bg=new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(18));return bg;
    }
    private TextView text(LinearLayout view,String label,int size,int color){
        TextView t=new TextView(this); t.setText(label);t.setTextColor(color);t.setTextSize(size);
        t.setPadding(dp(14),dp(10),dp(14),dp(10));view.addView(t);return t;
    }
    private Button button(LinearLayout view,String label,View.OnClickListener action){
        Button b=new Button(this);b.setText(label);b.setTextSize(16);b.setAllCaps(false);b.setTextColor(Color.WHITE);
        b.setBackground(card(0xff19536a));b.setMinHeight(dp(52));b.setOnClickListener(action);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(6));view.addView(b,lp);return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView root=new ScrollView(this);
        root.setBackgroundColor(0xff081725);
        root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(a.left,a.top,a.right,a.bottom);return in;
        });
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(12),dp(14),dp(24));root.addView(box);setContentView(root);
        text(box,"LinX  /  Bluetooth",25,Color.WHITE);
        text(box,"Только проверка приёма. Данные не подтверждены. Не использовать для терапии.",16,0xffffca80);
        reading=text(box,"—",32,0xff85eed6);reading.setBackground(card(0xff102f40));
        details=text(box,"Ожидание пакета",15,0xffb7cede);
        status=text(box,"Сверь последние знаки имени с номером на упаковке. При совпадении выбери датчик.",16,Color.WHITE);
        start=button(box,"Найти датчик",v->{if(session==null) requestScan();else stop("Поиск остановлен");});
        list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);box.addView(list);
        text(box,"Только пока открыт экран. Без сопряжения, отправки команд и записи в AAPS. Время отсчитывается от приёма пакета.",14,0xffb7cede);
        button(box,"Закрыть",v->finish());
    }
    private void requestScan(){
        if(checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED ||
           checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT},45);
        } else begin();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] result) {
        super.onRequestPermissionsResult(code,p,result);
        if(code!=45 || isFinishing())return;
        if(result.length==2 && result[0]==0 && result[1]==0)begin();
        else status.setText("Для поиска нужен доступ к устройствам поблизости.");
    }
    private void begin(){
        if(session!=null || isFinishing() || isDestroyed())return;
        try {
            BluetoothManager manager=getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            if(adapter==null || !adapter.isEnabled() || (scanner=adapter.getBluetoothLeScanner())==null) {
                stop("Включи Bluetooth и повтори поиск"); return;
            }
            session=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult r){
                    ui.post(()->{if(session==this) receive(r);});
                }
                @Override public void onScanFailed(int code){
                    ui.post(()->{if(session==this)stop("Ошибка Bluetooth "+code+". Повтори поиск через минуту.");});
                }
            };
            started=SystemClock.elapsedRealtime();
            start.setText("Остановить");
            status.setText("Ищу LinX и AiDEX X поблизости…");
            scanner.startScan(Collections.emptyList(),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),session);
            ui.post(tick);
        }catch(SecurityException|IllegalStateException|IllegalArgumentException ex){stop("Проверь Bluetooth и разрешения.");}
    }
    private void receive(ScanResult r){
        ScanRecord record=r.getScanRecord();
        if(record==null)return;
        String name=record.getDeviceName();
        if(!LinxFrame.matches(name))return;
        String address;
        try {address=r.getDevice().getAddress();}catch(SecurityException e){stop("Разрешение отозвано");return;}
        if(address==null || address.equals("02:00:00:00:00:00"))return;
        String id=name+"@"+address;
        if(selected==null){
            if(found.size()>=16 || found.containsKey(id))return;
            found.put(id,name);
            status.setText("Сверь имя со своим датчиком");
            button(list,name,v->{
                selected=id;stream=new LinxFrame.Stream();list.removeAllViews();
                status.setText(name+" · жду следующий пакет");
            });
            return;
        }
        if(!selected.equals(id))return;
        try{
            LinxFrame f=LinxFrame.parse(record.getBytes(),name);
            long now=SystemClock.elapsedRealtime();
            if(stream.accept(f,r.getTimestampNanos()/1000000L,now))status.setText(name+" · пакет принят");
            if(stream.conflict){stop("Разные значения за одну минуту. Приём остановлен.");return;}
            render(now);
        }catch(IllegalArgumentException invalid){
            status.setText(name+" · "+invalid.getMessage());
            reading.setText("—");details.setText("Пакет отклонён");
            stream.seen=-1;
        }
    }
    private void render(long now){
        if(stream==null || stream.seen<0)return;
        if(!stream.visible(now)){reading.setText("—");details.setText("Нет нового пакета более 90 с");return;}
        reading.setText(String.format(Locale.getDefault(),"%.1f ммоль/л",stream.value/18.0));
        details.setText(stream.value+" мг/дл · принято "+(now-stream.seen)/1000+" с назад\nМинута датчика "+stream.last+" · отсчётов "+stream.count);
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(session==null)return;
            long now=SystemClock.elapsedRealtime();
            if(now-started>=600000){stop("Проверка завершена. При необходимости повтори поиск.");return;}
            if(selected==null && found.isEmpty() && now-started>90000)
                status.setText("Датчик не виден. Активное соединение с другим приложением может скрывать пакеты.");
            render(now);ui.postDelayed(this,1000);
        }
    };
    private void stop(String msg){
        ScanCallback cb=session;session=null;ui.removeCallbacks(tick);
        try{if(scanner!=null && cb!=null)scanner.stopScan(cb);}catch(SecurityException|IllegalStateException ignored){}
        scanner=null;selected=null;stream=null;found.clear();list.removeAllViews();
        start.setText("Найти датчик");reading.setText("—");details.setText("Приём выключен");status.setText(msg);
    }
    @Override protected void onStop(){stop("Нажми «Найти датчик» для новой проверки");super.onStop();}
}
