// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;

// Session aggregates only. Never stores BLE payloads, identifiers or glucose.
final class PacketStats {
    int packets, truncated, multi, unchecked, zero, eight, nine, other;
    int previous=-1, advances, same, backwards, delta, unreadable;
    String layout="—", reason="Пакетов пока нет";

    void observe(byte[] bytes, LinxFrame.Diagnostics d) {
        packets++;
        int blocks=0;
        StringBuilder out=new StringBuilder();
        for(int i=0;i<bytes.length;){
            int n=bytes[i++]&255;
            if(n==0)break;
            if(n>bytes.length-i){truncated++;out.append(" обрыв");break;}
            int type=bytes[i]&255;
            if(out.length()>0)out.append(" · ");
            out.append(Integer.toHexString(type)).append('/').append(n-1);
            if(type==255){
                blocks++;
                if(n>=3 && bytes[i+1]==89 && bytes[i+2]==0)out.append(n==23?"*":"+");
            }
            i+=n;
        }
        if(blocks>1)multi++;
        layout=out.length()==0?"—":out.toString();
        if(d.status<0){unchecked++;return;}
        switch(d.status){
            case 0: zero++;break;
            case 8: eight++;break;
            case 9: nine++;break;
            default: other++;
        }
        if(!d.comparison.decoded())unreadable++;
        int minute=d.minute16;
        if(previous>=0){
            delta=minute-previous;
            if(delta>0)advances++;
            else if(delta==0)same++;
            else backwards++;
        }
        previous=minute;
    }
    String summary(){
        return "Байт 2 по пакетам с CRC ✓\n0 → "+zero+"     8 → "+eight+"     9 → "+nine+"     прочие → "+other+
            "\nМинута (16 бит) "+(previous<0?"—":Integer.toString(previous))+
            (advances+same+backwards==0?"":"   Δ "+(delta>0?"+":"")+delta)+
            "\nВперёд "+advances+" · без смены "+same+" · назад "+backwards;
    }
    String report(){
        return "LinX Diagnostic · сеанс\nПакетов "+packets+" · без подтверждения CRC "+unchecked+
            "\n"+summary()+"\nGlucy не разобрал "+unreadable+
            "\nНесколько FF в пакете "+multi+" · обрывы "+truncated+
            "\nПоследний пакет, тип (hex) / байт\n"+layout+
            "\n* основной формат 0059, + другой размер 0059"+
            "\nПоследний результат\n"+reason;
    }
}
