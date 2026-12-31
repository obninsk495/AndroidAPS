// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;
import java.util.ArrayList;
final class History {
    static final class Point {
        final long time;
        final int minute,mg;
        Point(long time,int minute,int mg){this.time=time;this.minute=minute;this.mg=mg;}
    }
    final ArrayList<Point> rows=new ArrayList<>();
    boolean add(long t,int minute,int mg){
        Point p=last();
        if(t<=0 || minute<60 || minute>=21600 || mg<18 || mg>800 ||
            (p!=null && (minute<=p.minute || t<=p.time)))return false;
        rows.add(new Point(t,minute,mg));
        while(rows.size()>1440 || rows.get(0).time<t-86400000L)rows.remove(0);
        return true;
    }
    Point last(){return rows.isEmpty()?null:rows.get(rows.size()-1);}
    String delta(){
        if(rows.size()<2)return "";
        Point a=rows.get(rows.size()-2),b=last();
        if(b.minute-a.minute!=1 || b.time-a.time<30000 || b.time-a.time>90000)return "";
        return String.format(java.util.Locale.getDefault(),"%+.1f за минуту",(b.mg-a.mg)/18.0);
    }
    String encode(){
        StringBuilder b=new StringBuilder();
        for(Point p:rows)b.append(p.time).append(',').append(p.minute).append(',').append(p.mg).append(';');
        return b.toString();
    }
    static History read(String raw){
        History h=new History();
        for(String row:raw.split(";")){
            String[] v=row.split(",");
            if(v.length==3)try{h.add(Long.parseLong(v[0]),Integer.parseInt(v[1]),Integer.parseInt(v[2]));}catch(NumberFormatException ignored){}
        }
        return h;
    }
}