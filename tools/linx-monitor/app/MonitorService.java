// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;
import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.*;
import android.content.*;
import java.util.*;

public final class MonitorService extends Service {
    static MonitorService active;
    static final String LIVE="linx_live", LOST="linx_missing";
    static final long LIMIT=90000;
    final Handler ui=new Handler(Looper.getMainLooper());
    final LinxFrame.Stream data=new LinxFrame.Stream();
    final Set<String> choices=new LinkedHashSet<>();
    final LinxFrame.Diagnostics details=new LinxFrame.Diagnostics();
    final PacketStats stats=new PacketStats();
    long lastPacket=-1;
    final BroadcastComparison.Session comparisonSession=new BroadcastComparison.Session();
    final RadioProbe probe=new RadioProbe();
    final Map<String,String> signals=new HashMap<>();
    History history;
    String selected="",address="",diagnosis="";
    long started,nextTry;
    int bad,retries,total,named,cgm,similar;
    static final ParcelUuid CGM=ParcelUuid.fromString("0000181f-0000-1000-8000-00805f9b34fb");
    boolean blocked,alert;
    BluetoothLeScanner scanner;
    ScanCallback cb;
    NotificationManager nm;
    SharedPreferences store;

    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();
        store=getSharedPreferences("linx_test_private",MODE_PRIVATE);
        nm=getSystemService(NotificationManager.class);
        NotificationChannel live=new NotificationChannel(LIVE,"Состояние приёма",NotificationManager.IMPORTANCE_LOW);
        live.setShowBadge(false);nm.createNotificationChannel(live);
        nm.createNotificationChannel(new NotificationChannel(LOST,"Нет свежих данных",NotificationManager.IMPORTANCE_HIGH));
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null || "stop".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(active!=null)return START_NOT_STICKY;
        String sn=intent.getStringExtra("serial");
        if(sn!=null&&sn.matches("[A-Z0-9]{10,18}"))probe.serial=sn;
        probe.log(probe.serial.isEmpty()?"Поиск без фильтра номера":"Поиск по номеру");
        selected=intent.getStringExtra("device");
        if(!LinxFrame.matches(selected))selected="";
        history=History.read(store.getString("rows",""));
        if(!selected.isEmpty()&&!store.getString("name","").equals(selected))selected="";
        if(!selected.isEmpty())restore();
        started=SystemClock.elapsedRealtime();
        startForeground(471104,notification(false,"Запуск Bluetooth"));
        active=this;
        scan();ui.post(tick);
        return START_NOT_STICKY;
    }
    void restore(){
        History.Point p=history.last();
        if(p!=null){data.last=p.minute;data.value=p.mg;}
        address=store.getString("mac","");
    }
    void select(String id){
        if(!selected.isEmpty()||!choices.contains(id))return;
        int split=id.indexOf('@');
        String name=id.substring(0,split);
        if(!name.equals(store.getString("name","")))history=new History();
        probe.log("Датчик выбран · жду новый пакет");
        selected=name;address=id.substring(split+1);
        store.edit().putString("name",selected).putString("mac",address).putString("rows",history.encode()).apply();
        restore();endScan();scan();started=SystemClock.elapsedRealtime();
        nm.notify(471104,notification(false,"Жду следующий пакет"));
    }
    Notification notification(boolean warning,String label){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MonitorActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,MonitorService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder n=new Notification.Builder(this,warning?LOST:LIVE)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(open)
            .setContentTitle(warning?"LinX · Нет данных":"LinX · Тестовый приём")
            .setContentText(label).setOngoing(!warning).setOnlyAlertOnce(true);
        if(!warning)n.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Остановить",stop).build());
        return n.build();
    }
    void endScan(){
        ScanCallback old=cb;cb=null;
        if(scanner!=null && old!=null)try{scanner.stopScan(old);}catch(RuntimeException ignored){}
        scanner=null;
    }
    void failure(String why){
        probe.log(why);
        endScan();diagnosis=why;retries++;
        nextTry=SystemClock.elapsedRealtime()+Math.min(120000,30000*Math.min(retries,4));
    }
    void scan(){
        try{
            BluetoothManager m=getSystemService(BluetoothManager.class);
            BluetoothAdapter a=m==null?null:m.getAdapter();
            if(a==null || !a.isEnabled() || (scanner=a.getBluetoothLeScanner())==null){failure("Bluetooth недоступен");return;}
            cb=new ScanCallback(){
                @Override public void onScanFailed(int code){ui.post(()->{if(this==cb)failure("Ошибка поиска "+code);});}
                @Override public void onScanResult(int type,ScanResult r){ui.post(()->{if(this==cb)receive(r);});}
            };
            boolean discover=selected.isEmpty();
            List<ScanFilter> filters=discover?Collections.emptyList():
                Collections.singletonList(new ScanFilter.Builder().setDeviceAddress(address).build());
            scanner.startScan(filters,new ScanSettings.Builder().setScanMode(discover?
                ScanSettings.SCAN_MODE_LOW_LATENCY:ScanSettings.SCAN_MODE_BALANCED).build(),cb);
            diagnosis="";
        }catch(RuntimeException ex){failure("Проверь Bluetooth и разрешения");}
    }
    void receive(ScanResult r){
        if(blocked)return;
        ScanRecord rec=r.getScanRecord();
        total++;
        if(rec==null)return;
        String name=rec.getDeviceName(),mac;
        if(rec.getServiceUuids()!=null && rec.getServiceUuids().contains(CGM))cgm++;
        boolean allowed=probe.observe(name,rec.getBytes(),r.getRssi());
        if(name==null)return;
        named++;
        if(!LinxFrame.matches(name)){
            String lower=name.toLowerCase(Locale.ROOT);
            if(lower.startsWith("linx")||lower.startsWith("aidex")||lower.startsWith("lumiflex"))similar++;
            return;
        }
        if(!allowed)return;
        try{mac=r.getDevice().getAddress();}catch(SecurityException ex){failure("Нет разрешения");return;}
        if(mac==null||mac.equals("02:00:00:00:00:00"))return;
        if(selected.isEmpty()){
            String id=name+"@"+mac;
            if(choices.size()<12||choices.contains(id)){choices.add(id);signals.put(id,probe.signal);}
            return;
        }
        if(!selected.equals(name)||!address.equals(mac))return;
        long now=SystemClock.elapsedRealtime(),at=r.getTimestampNanos()/1000000L;
        try{
            lastPacket=at;
            LinxFrame f;
            byte[] packet=rec.getBytes();
            try {f=LinxFrame.parse(packet,name,details);}
            finally {stats.observe(packet,details);comparisonSession.observe(details.comparison,at,now);}
            if(!data.accept(f,at,now)){
                diagnosis=at<0||at>now||now-at>15000||at<data.seen?"Запоздалый пакет":
                    f.minute<data.last?"Минута уменьшилась":"Повтор минуты";
                if(data.conflict){blocked=true;diagnosis="Конфликт данных. Проверь датчик.";endScan();refresh();}
                probe.log(diagnosis);return;
            }
            if(!history.add(System.currentTimeMillis()-(now-at),f.minute,f.mg)){
                blocked=true;diagnosis="Проверь время телефона и датчика";endScan();probe.log(diagnosis);refresh();return;
            }
            store.edit().putString("rows",history.encode()).apply();
            diagnosis="";retries=0;refresh();
        }catch(IllegalArgumentException ex){
            bad++;diagnosis=ex.getMessage();probe.log(diagnosis);data.seen=-1;refresh();
        } finally {
            stats.reason=diagnosis.isEmpty()?"Принят":diagnosis;
            if(details.comparison!=null)stats.reason+="\n"+details.comparison.describe().split("\\n")[0];
        }
    }
    boolean fresh(){return !blocked && data.visible(SystemClock.elapsedRealtime());}
    void refresh(){
        long now=SystemClock.elapsedRealtime();
        boolean current=fresh();
        String brief=selected.isEmpty()?"Поиск датчиков":current?String.format(Locale.getDefault(),"%.1f ммоль/л · %d с назад · тест",data.value/18.0,(now-data.seen)/1000):"Нет свежего отсчёта";
        nm.notify(471104,notification(false,brief));
        if(!selected.isEmpty()&&!current&&(blocked || now-(data.seen<0?started:data.seen)>=LIMIT)){
            if(!alert)nm.notify(471105,notification(true,"Проверь связь. Сверь показания с основным устройством."));
            alert=true;
        }else if(current){nm.cancel(471105);alert=false;}
    }
    final Runnable tick=new Runnable(){
        public void run(){
            long now=SystemClock.elapsedRealtime();
            if(selected.isEmpty()&&now-started>300000){stopSelf();return;}
            if(!blocked){
                if(cb==null&&now>=nextTry)scan();
                else if(cb!=null)try{
                    if(!getSystemService(BluetoothManager.class).getAdapter().isEnabled())failure("Bluetooth выключен");
                }catch(RuntimeException ex){failure("Проверь разрешения");}
            }
            refresh();ui.postDelayed(this,5000);
        }
    };
    @Override public void onDestroy(){
        if(active==this){
            String report="Последний сеанс · BLE "+total+" · CGM "+cgm+"\n"+probe.summary()+"\n"+probe.journal();
            if(stats.packets>0)report=stats.report();
            store.edit().putString("radioReport",report).apply();
        }
        active=null;endScan();ui.removeCallbacksAndMessages(null);nm.cancel(471105);stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}