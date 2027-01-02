// SPDX-License-Identifier: GPL-3.0-or-later
// Advertising layout and CRC based on Juggluco, Jaap Korthals Altes.
// https://github.com/j-kaltes/Juggluco/tree/primary/Common/src/main/cpp/aidexx
package app.aaps.linx;

final class LinxFrame {
    final int minute, mg;
    private LinxFrame(int minute, int mg) { this.minute=minute; this.mg=mg; }
    private static int u(byte[] b,int at) { return b[at]&255; }
    private static int word(byte[] b,int at) { return u(b,at) | u(b,at+1)<<8; }
    private static int dword(byte[] b,int at) { return word(b,at) | word(b,at+2)<<16; }
    private static void check(boolean ok,String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }
    static boolean matches(String name) {
        return name != null && name.matches("(?:LinX-|AiDEX X-)[A-Za-z0-9]{10,18}");
    }
    // Parse individual AD elements. Android's manufacturer map may overwrite the first 0059 element.
    static final class Diagnostics {
        int minute16=-1,status=-1,quality=-1;
        BroadcastComparison comparison;
        boolean valid;
        void clear(){comparison=null;minute16=status=quality=-1;valid=false;}
        String describe(){
            if(status<0)return "";
            return "CRC ✓   ·   байт 2 = "+status+"\nФлаг valid "+(valid?1:0)+"   ·   поле quality "+quality;
        }
    }
    static LinxFrame parse(byte[] packet, String selected) {
        return parse(packet,selected,null);
    }
    static LinxFrame parse(byte[] packet,String selected,Diagnostics details) {
        if(details!=null)details.clear();
        check(packet!=null && matches(selected),"Нет данных");
        boolean named=false, service=false, haveName=false;
        int offset=-1;
        for (int i=0;i<packet.length;) {
            int n=u(packet,i++);
            if (n==0) break;
            check(n<=packet.length-i,"Обрезанный пакет");
            int type=u(packet,i);
            if(type==9) {
                check(!haveName,"Два имени");
                haveName=true;
                named=selected.equals(new String(packet,i+1,n-1,java.nio.charset.StandardCharsets.US_ASCII));
            }
            if(type==2 || type==3) {
                check(n%2==1,"Неверный список сервисов");
                for(int j=i+1;j<i+n;j+=2) if(word(packet,j)==0x181f) service=true;
            }
            if(type==255 && n==23 && word(packet,i+1)==0x59) {
                check(offset<0,"Два блока показаний");
                offset=i+3;
            }
            i+=n;
        }
        check(named && service && offset>=0,"Формат пакета не подтверждён");
        int seed=0;
        for(int i=0;i<16;i+=4) seed+=dword(packet,offset+i);
        int crc=Integer.remainderUnsigned(seed,0x7fa777);
        for(int i=0;i<16;i++) {
            crc^=u(packet,offset+i)<<24;
            for(int bit=0;bit<8;bit++) crc=crc<<1 ^ (crc<0 ? 0x04c11db7 : 0);
        }
        check(crc==dword(packet,offset+16),"Ошибка контрольной суммы");
        int minute=word(packet,offset), raw=word(packet,offset+5), mg=raw&1023;
        if(details!=null){
            details.comparison=BroadcastComparison.decode(packet,offset,mg);
            details.minute16=minute;
            details.status=u(packet,offset+2);
            details.quality=u(packet,offset+7);
            details.valid=(raw&0x8000)!=0;
        }
        check(u(packet,offset+2)==0,"Байт 2 не равен нулю · "+u(packet,offset+2));
        check(minute>=60 && minute<21600,"Вне тестового диапазона времени");
        check((raw&0x8000)!=0 && mg>=18 && mg<=800,"Недействительное значение");
        return new LinxFrame(minute,mg);
    }

    static final class Stream {
        int last=-1, count=0, value=0;
        long seen=-1;
        boolean conflict=false;
        boolean accept(LinxFrame f,long received,long now) {
            if(conflict || received<0 || received>now || now-received>15000 || received<seen || f.minute<last) return false;
            if(f.minute==last) {
                if(value!=f.mg) conflict=true;
                return false;
            }
            count++;
            last=f.minute; value=f.mg; seen=received;
            return true;
        }
        boolean visible(long now) { return !conflict && seen>=0 && now>=seen && now-seen<90000; }
    }
}
