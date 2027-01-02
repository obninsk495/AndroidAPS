// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;

// Diagnostic comparison of already identified, CRC-checked broadcasts only.
// Reference: ctqvva/Glucy 3bbcec17d600d3be15b814a125eb824e03ee69e7
// AiDexBleManager.kt, parseBroadcastSamplePayload (7250-7287). Not the live driver.
final class BroadcastComparison {
    final int offset;
    private final int candidate;
    final boolean shortOffset, lowByte, sameFields;
    private static boolean inRange(int n){return n>=20 && n<=500;}
    private BroadcastComparison(int wide,int narrow,int packed,int low,int strict){
        shortOffset=wide<=0||wide>43200;
        offset=shortOffset?narrow:wide;
        lowByte=!inRange(packed)&&inRange(low);
        candidate=inRange(packed)?packed:lowByte?low:0;
        sameFields=offset==narrow && candidate==strict;
    }
    static BroadcastComparison decode(byte[] b,int i,int strict){
        if(b==null||i<0||i>b.length-7)return null;
        int narrow=(b[i]&255)|((b[i+1]&255)<<8);
        int wide=narrow|((b[i+2]&255)<<16)|((b[i+3]&255)<<24);
        int low=b[i+5]&255;
        return new BroadcastComparison(wide,narrow,low|((b[i+6]&3)<<8),low,strict);
    }
    boolean decoded(){return offset>0&&offset<=43200&&candidate!=0;}
    String describe(){
        if(!decoded())return offset<=0||offset>43200?"Glucy · смещение вне диапазона":"Glucy · код вне диапазона";
        return "Glucy · пакет разобран\nМинута датчика "+offset+" · "+(shortOffset?"16 бит":"32 бита")
            +"\nПоле данных · "+(lowByte?"резервные 8 бит":"10 бит")
            +"\n"+(sameFields?"Числовые поля совпали":"Числовые поля различаются");
    }
    String compare(String input){
        if(!decoded())return "Нет данных для сравнения";
        String s=input.trim().replace(',','.');
        if(!s.matches("[0-9]{1,2}([.][0-9])?"))return "Введи число с одной цифрой после запятой";
        int tenths=Math.round(Float.parseFloat(s)*10f);
        return tenths==Math.round(candidate*10f/18f)?"Совпало до 0,1 ммоль/л":"Не совпало до 0,1 ммоль/л";
    }

    // Track receipt separately from sequence progress. Repeats cannot extend freshness.
    static final class Session {
        private int last=-1,previous;
        private long advanced=-1;
        private boolean conflict;
        int unique,repeats;
        String result="";
        boolean eligible(BroadcastComparison c,long now){
            return c!=null&&c.decoded()&&!conflict&&last==c.offset&&previous==c.candidate
                &&advanced>=0&&now>=advanced&&now-advanced<90000;
        }
        void observe(BroadcastComparison c,long stamp,long now){
            if(c==null||!c.decoded()){result="Разбор не завершён";return;}
            if(stamp<0||stamp>now||now-stamp>15000||stamp<advanced||c.offset<last){
                result="Запоздалый пакет";return;
            }
            if(last==c.offset){
                if(previous!=c.candidate)conflict=true;
                else repeats++;
                result=conflict?"Конфликт одной минуты":"Повтор минуты";
                return;
            }
            last=c.offset;previous=c.candidate;advanced=stamp;unique++;conflict=false;
            result="Новая минута";
        }
        String summary(){return result+" · минут "+unique+" · повторов "+repeats;}
    }
}
