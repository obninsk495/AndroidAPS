// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;
import java.util.Locale;
import java.util.ArrayDeque;

final class RadioProbe {
    final ArrayDeque<String> events=new ArrayDeque<>();
    String serial="";
    int anonymous,other,partial,matches,missing;
    String signal="",candidate="";
    static boolean shape(byte[] packet){
        if(packet==null)return false;
        boolean cgm=false,block=false;
        for(int i=0;i<packet.length;){
            int n=packet[i++]&255;
            if(n==0)break;
            if(n>packet.length-i)return false;
            int t=packet[i]&255;
            if(t==2||t==3){
                if(n%2==0)return false;
                for(int j=i+1;j<i+n;j+=2)if(packet[j]==31&&packet[j+1]==24)cgm=true;
            }
            if(t==255&&n==23&&packet[i+1]==89&&packet[i+2]==0)block=true;
            i+=n;
        }
        return cgm&&block;
    }
    static String strength(int rssi){return rssi>=-127&&rssi<=20?rssi+" дБм":"RSSI неизвестен";}
    void log(String message){
        String stamp=new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new java.util.Date());
        events.addFirst(stamp+"  "+message);
        if(events.size()>8)events.removeLast();
    }
    boolean observe(String name,byte[] packet,int rssi){
        if(name==null||name.isEmpty()){
            missing++;
            if(shape(packet)){
                anonymous++;candidate=strength(rssi);
                if(anonymous==1)log("Похожая структура без имени · "+candidate);
            }
            return false;
        }
        if(!LinxFrame.matches(name)){
            if(!serial.isEmpty()&&name.toUpperCase(Locale.ROOT).endsWith(serial)){
                partial++;
                if(partial==1)log("Номер совпал, формат имени неизвестен");
            }
            return false;
        }
        if(!serial.isEmpty()&&!name.substring(name.indexOf('-')+1).equalsIgnoreCase(serial)){
            other++;if(other==1)log("Другой серийный номер");
            return false;
        }
        matches++;signal=strength(rssi);
        if(matches==1)log("Найдено подходящее имя · "+signal);
        return true;
    }
    String summary(){
        return "Без имени "+missing+" · похожий формат "+anonymous+(anonymous==0?"":" · "+candidate)
            +"\nСовпадений "+matches+" · других "+other+(partial==0?"":" · нестандартных "+partial);
    }
    String journal(){return String.join("\n",events);}
}
