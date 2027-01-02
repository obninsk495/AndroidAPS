// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;

public final class MonitorActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clock=new SimpleDateFormat("HH:mm",Locale.getDefault());
    private TextView status,current,sub,notes,recent,heading;
    private Button start,forget;
    private EditText serial;
    private TextView log,comparison;
    private Button verify,reportButton;
    private String filter="";
    private LinearLayout list,ranges;
    private Graph graph;
    private SharedPreferences store;
    private History cached;
    private String pending="",error="",shown="";
    private int hours=3;
    private final int white=0xfff0f7ff,mint=0xff7cedd2,gray=0xffafc6db;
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

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        store=getSharedPreferences("linx_test_private",MODE_PRIVATE);
        ScrollView root=new ScrollView(this);
        root.setBackgroundColor(0xff081725);
        root.setOnApplyWindowInsetsListener((v,in)->{
            if(Build.VERSION.SDK_INT<30)return in;
            Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(a.left,a.top,a.right,a.bottom);return in;
        });
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12),dp(10),dp(12),dp(24));root.addView(box);setContentView(root);box.setFocusableInTouchMode(true);box.requestFocus();
        heading=text(box,"LinX  ·  Монитор",22,white);
        text(box,"Diagnostic · не для терапии",15,0xffffcc83);
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(card(0xff102f40));box.addView(hero);
        current=text(hero,"—",34,mint);
        sub=text(hero,"",15,white);
        status=text(box,"",15,gray);
        status.setTextIsSelectable(false);
        comparison=text(box,"",15,white);
        comparison.setBackground(card(0xff13394b));
        verify=button(box,"Сверить с Juggluco NG",v->compareNow());
        comparison.setVisibility(View.GONE);verify.setVisibility(View.GONE);
        serial=new EditText(this);
        serial.setHint("Серийный номер · необязательно");
        serial.setTextColor(white);serial.setHintTextColor(gray);
        serial.setSingleLine(true);serial.setTextSize(15);
        serial.setMinHeight(dp(50));serial.setSaveEnabled(false);
        serial.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        serial.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        box.addView(serial,new LinearLayout.LayoutParams(-1,-2));
        start=button(box,"Найти датчик",v->{
            MonitorService s=MonitorService.active;
            if(s==null)begin(store.getString("name",""));
            else {stopService(new Intent(this,MonitorService.class));error="";cached=null;}
        });
        list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);box.addView(list);
        reportButton=button(box,"Отчёт за сеанс",v->{
            MonitorService active=MonitorService.active;
            String report=active==null?store.getString("radioReport",""):active.stats.report();
            new AlertDialog.Builder(this).setTitle("Локальный отчёт")
                .setMessage(report).setPositiveButton("Закрыть",null).show();
        });
        log=text(box,"",14,gray);
        log.setBackground(card(0xff102537));
        ranges=new LinearLayout(this);box.addView(ranges);
        for(int h:new int[]{1,3,6,24}){
            Button b=button(ranges,h+" ч",v->{hours=h;updateRange(ranges);graph.invalidate();});
            b.setTag(h);b.setTextSize(14);b.setMinWidth(0);b.setPadding(0,0,0,0);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),dp(6),dp(2),dp(6));b.setLayoutParams(lp);
        }
        updateRange(ranges);
        graph=new Graph();graph.setBackground(card(0xff102537));box.addView(graph,new LinearLayout.LayoutParams(-1,dp(195)));
        notes=text(box,"",14,gray);recent=text(box,"",16,white);
        forget=button(box,"Сменить датчик / очистить",v->new AlertDialog.Builder(this)
            .setMessage("Удалить историю и забыть датчик на этом телефоне?").setNegativeButton("Отмена",null)
            .setPositiveButton("Удалить",(d,w)->{
                if(MonitorService.active==null){store.edit().clear().apply();cached=null;error="";render();}
            }).show());
        text(box,"Данные хранятся на телефоне. График показывает время приёма. Разрывы оставлены пустыми. При остановке приложения Android уведомления могут не прийти.",14,gray);
    }
    void updateRange(LinearLayout ranges){
        for(int i=0;i<ranges.getChildCount();i++){
            Button b=(Button)ranges.getChildAt(i);
            boolean on=(Integer)b.getTag()==hours;
            b.setSelected(on);b.setBackground(card(on?mint:0xff102537));
            b.setTextColor(on?0xff082335:white);
        }
    }
    void begin(String name){
        if(Build.VERSION.SDK_INT<31){error="Для поиска LinX нужен Android 12 или новее";return;}
        error="";pending=name;
        filter=name.isEmpty()?serial.getText().toString().trim().toUpperCase(Locale.ROOT):"";
        if(!filter.isEmpty()&&!filter.matches("[A-Z0-9]{10,18}")){
            error="Введи 10–18 латинских букв и цифр без префикса или оставь поле пустым";return;
        }
        ArrayList<String> need=new ArrayList<>();
        for(String p:new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT","android.permission.POST_NOTIFICATIONS"}){
            if(p.endsWith("POST_NOTIFICATIONS")&&Build.VERSION.SDK_INT<33)continue;
            if(checkSelfPermission(p)!=0)need.add(p);
        }
        if(!need.isEmpty()){requestPermissions(need.toArray(new String[0]),44);return;}
        try{startForegroundService(new Intent(this,MonitorService.class).putExtra("device",name).putExtra("serial",filter));}
        catch(RuntimeException e){error="Не удалось запустить приём. Проверь разрешения.";}
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] result){
        super.onRequestPermissionsResult(code,p,result);
        if(code!=44 || result.length==0)return;
        for(int r:result)if(r!=0){error="Разреши уведомления и доступ к устройствам поблизости.";return;}
        begin(pending);
    }
    final Runnable tick=new Runnable(){public void run(){render();ui.postDelayed(this,1000);}};
    @Override public void onStart(){super.onStart();cached=null;ui.post(tick);}
    @Override public void onStop(){ui.removeCallbacks(tick);super.onStop();}
    String mg(int n){return String.format(Locale.getDefault(),"%.1f",n/18.0);}
    void compareNow(){
        MonitorService s=MonitorService.active;
        if(s==null||s.blocked)return;
        final BroadcastComparison frozen=s.details.comparison;
        if(!s.comparisonSession.eligible(frozen,SystemClock.elapsedRealtime()))return;
        String stamp=new SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(
            new Date(System.currentTimeMillis()-(SystemClock.elapsedRealtime()-s.lastPacket)));
        EditText input=new EditText(this);
        input.setSingleLine(true);input.setHint("ммоль/л");input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        new AlertDialog.Builder(this).setTitle("Сверка · минута "+frozen.offset)
            .setMessage("Пакет получен в "+stamp+". Введи показание Juggluco NG за тот же момент. Ввод не сохраняется.")
            .setView(input).setNegativeButton("Отмена",null)
            .setPositiveButton("Сравнить",(d,n)->{
                String result=MonitorService.active==s&&!s.blocked&&s.details.comparison!=null&&
                    s.comparisonSession.eligible(frozen,SystemClock.elapsedRealtime())?
                    frozen.compare(input.getText().toString()):"Пакет сменился или устарел. Повтори сверку.";
                new AlertDialog.Builder(this).setTitle("Сверка · "+stamp)
                    .setMessage(result+"\n\nЭто тест декодирования. Время приёма может отличаться от времени измерения. Не для терапии.")
                    .setPositiveButton("Закрыть",null).show();
            }).show();
    }
    void render(){
        MonitorService s=MonitorService.active;
        String name=s==null?store.getString("name",""):s.selected;
        serial.setVisibility(s==null&&name.isEmpty()?View.VISIBLE:View.GONE);
        String events=s==null?store.getString("radioReport",""):"Журнал · последние события\n"+s.probe.journal();
        reportButton.setVisibility((s==null?!events.isEmpty():s.stats.packets>0)?View.VISIBLE:View.GONE);
        log.setText(events);log.setVisibility(events.isEmpty()?View.GONE:View.VISIBLE);
        boolean live=s!=null&&s.fresh();
        if(s!=null)cached=s.history;
        if(cached==null)cached=History.read(store.getString("rows",""));
        heading.setText(name.isEmpty()?"LinX  ·  Монитор":"LinX   ·   …"+name.substring(Math.max(0,name.length()-5)));
        start.setText(s!=null?"Остановить":name.isEmpty()?"Найти датчик":"Возобновить приём");
        forget.setVisibility(s==null&&!name.isEmpty()?View.VISIBLE:View.GONE);
        current.setText(live?mg(s.data.value)+" ммоль/л":"—");
        sub.setText(live?s.data.value+" мг/дл   "+cached.delta()+"\nПринято "+(SystemClock.elapsedRealtime()-s.data.seen)/1000+" с назад":
            s==null?"Приём выключен":name.isEmpty()?"Поиск · до 5 минут":"Нет свежего отсчёта");
        String label=s==null?"Проверь последние символы номера на упаковке перед выбором датчика.":
            name.isEmpty()?"Выбери свой датчик из списка":"Фоновый приём · "+s.data.count+" новых · отклонено "+s.bad;
        if(s!=null&&name.isEmpty()){
            label=(s.probe.serial.isEmpty()?"Все датчики":"По номеру …"+s.probe.serial.substring(s.probe.serial.length()-5))+"\nПакеты BLE "+s.total+" · с именем "+s.named+"\nCGM "+s.cgm+" · похожих "+s.similar+"\n"+s.probe.summary()+
                "\n"+(s.choices.isEmpty()?"Оставь экран включённым до 5 минут":"Сверь номер на упаковке и выбери датчик");
        }
        if(s!=null&&!name.isEmpty()){
            if(s.lastPacket<0)label="Датчик выбран · жду пакет";
            else {
                label="Пакет "+Math.max(0,(SystemClock.elapsedRealtime()-s.lastPacket)/1000)+" с назад   ·   принято "+s.data.count+"   ·   отклонено "+s.bad;
                if(s.details.status>=0)label+="\n"+s.details.describe();
            }
        }
        if(s!=null&&!name.isEmpty()&&!s.probe.signal.isEmpty())label+="\nПоследний сигнал "+s.probe.signal;
        if(s!=null&&!s.diagnosis.isEmpty())label+="\n"+s.diagnosis;
        if(s!=null && s.stats.packets>0)label+="\n"+s.stats.summary();
        BroadcastComparison diag=s==null?null:s.details.comparison;
        boolean canCompare=diag!=null&&!s.blocked&&s.comparisonSession.eligible(diag,SystemClock.elapsedRealtime());
        comparison.setVisibility(diag==null?View.GONE:View.VISIBLE);
        verify.setVisibility(canCompare?View.VISIBLE:View.GONE);
        if(diag!=null){
            String strict=s.stats.reason.startsWith("Принят")?"Основной разбор · принят":"Основной разбор · исключён";
            String why=s.blocked?"приём остановлен":!diag.decoded()?"пакет не разобран":
                s.comparisonSession.result.equals("Конфликт одной минуты")?"конфликт данных":
                s.comparisonSession.result.equals("Запоздалый пакет")?"запоздалый пакет":"нет свежей минуты";
            comparison.setText(strict+"\n"+diag.describe()+"\n"+s.comparisonSession.summary()
                +(canCompare?"":"\nСверка недоступна · "+why));
        }
        status.setTextColor(s!=null&&!s.diagnosis.isEmpty()?0xffffcd8a:gray);
        graph.setVisibility(cached.rows.isEmpty()?View.GONE:View.VISIBLE);
        ranges.setVisibility(cached.rows.isEmpty()?View.GONE:View.VISIBLE);
        recent.setVisibility(cached.rows.isEmpty()?View.GONE:View.VISIBLE);
        if(s!=null&&!s.nm.areNotificationsEnabled())label+="\nУведомления отключены";
        status.setText(error.isEmpty()?label:error);
        String ids=s!=null&&name.isEmpty()?s.choices.toString()+s.signals.toString():"";
        if(!shown.equals(ids)){
            shown=ids;list.removeAllViews();
            if(!ids.isEmpty())for(String id:s.choices)button(list,id.substring(0,id.indexOf('@'))+" · …"+id.substring(id.length()-5)+"\n"+s.signals.get(id),v->{
                if(MonitorService.active==s)s.select(id);
                render();
            });
        }
        graph.invalidate();
        notes.setText(cached.rows.isEmpty()?"График появится после первого принятого отсчёта.":"За "+hours+" ч · ммоль/л   /   В истории "+cached.rows.size()+" отсч.");
        StringBuilder lines=new StringBuilder("Последние отсчёты");
        for(int i=cached.rows.size()-1;i>=Math.max(0,cached.rows.size()-6);i--){
            History.Point p=cached.rows.get(i);
            lines.append("\n").append(clock.format(new Date(p.time))).append("     ").append(mg(p.mg)).append("     ").append(p.mg).append(" мг/дл");
        }
        recent.setText(lines.toString());
    }
    final class Graph extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Graph(){super(MonitorActivity.this);}
        @Override public void onDraw(Canvas c){
            if(cached==null)return;
            long now=System.currentTimeMillis(),span=hours*3600000L,from=now-span;
            float left=dp(35),right=getWidth()-dp(14),bottom=getHeight()-dp(30),top=dp(18);
            float max=12;
            for(History.Point p:cached.rows)if(p.time>=from&&p.time<=now)max=Math.max(max,(float)Math.ceil(p.mg/72.0)*4);
            paint.setTextSize(dp(11));paint.setStrokeWidth(dp(1));
            for(int i=0;i<=4;i++){
                float y=bottom-i*(bottom-top)/4f;
                paint.setColor(0xff294255);c.drawLine(left,y,right,y,paint);
                paint.setColor(gray);c.drawText(Integer.toString((int)(i*max/4)),dp(8),y+dp(4),paint);
            }
            for(int i=0;i<=3;i++){
                String stamp=clock.format(new Date(from+i*span/3));
                c.drawText(stamp,Math.min(getWidth()-paint.measureText(stamp)-dp(6),left+i*(right-left)/3f-dp(13)),bottom+dp(19),paint);
            }
            paint.setColor(mint);paint.setStrokeWidth(dp(2));
            History.Point prev=null;float px=0,py=0;
            for(History.Point p:cached.rows){
                if(p.time<from||p.time>now)continue;
                float x=left+(p.time-from)*(right-left)/span,y=bottom-p.mg*(bottom-top)/(18f*max);
                if(prev!=null&&p.minute==prev.minute+1&&p.time-prev.time<=90000)c.drawLine(px,py,x,y,paint);
                c.drawCircle(x,y,dp(2),paint);prev=p;px=x;py=y;
            }
        }
    }
}