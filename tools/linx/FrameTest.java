package app.aaps.linx;
import java.util.Arrays;
public final class FrameTest {
    static final String NAME="LinX-1234567890";
    static byte[] bytes(String s){return java.util.HexFormat.of().parseHex(s);}
    static void reject(byte[] data,String name,String msg){
        try{LinxFrame.parse(data,name);throw new AssertionError();}
        catch(IllegalArgumentException ex){if(msg!=null && !ex.getMessage().contains(msg))throw ex;}
    }
    public static void main(String[] args){
        byte[] ref=bytes("02010603021f1817ff5900605401001f5c803e54803a4e803600007eaedd011309416944455820582d3232323232413257433808ff590000f4058a360000");
        reject(ref,"AiDEX X-22222A2WC8","Байт 2 не равен нулю");
        byte[] b=bytes("02010603021f1817ff59007d0000001f68803e54803a4e80360000e1d9a83210094c696e582d31323334353637383930");
        RadioProbe probe=new RadioProbe();
        probe.serial="1234567890";
        byte[] anon=Arrays.copyOf(b,31);
        assert RadioProbe.shape(anon);
        assert !probe.observe(null,anon,-65) && probe.anonymous==1;
        assert !probe.observe("AiDEX X-1234567891",b,-51) && probe.other==1;
        assert probe.observe("AiDEX X-1234567890",b,-72) && probe.signal.startsWith("-72");
        assert !probe.observe("Unknown-1234567890",b,-44) && probe.partial==1;
        for(int i=0;i<31;i++)assert !RadioProbe.shape(Arrays.copyOf(anon,i));
        for(int i=0;i<12;i++)probe.log("event "+i);
        assert probe.events.size()==8 && probe.events.getFirst().endsWith("event 11");
        assert !probe.journal().contains(probe.serial);
        System.out.println("PASS: anonymous structure, serial filter, RSSI and journal");
        LinxFrame.Diagnostics d=new LinxFrame.Diagnostics();
        try { LinxFrame.parse(ref,"AiDEX X-22222A2WC8",d);throw new AssertionError(); }
        catch(IllegalArgumentException ex){assert d.status==1 && d.valid && d.quality==62;}
        byte[] eight=bytes("02010603021f1817ff59007d0008001f68803e54803a4e80360000077df8d110094c696e582d31323334353637383930");
        try {LinxFrame.parse(eight,NAME,d);throw new AssertionError();}
        catch(IllegalArgumentException ex){assert d.status==8 && d.valid && d.quality==62 && ex.getMessage().endsWith(" 8");}
        BroadcastComparison x=d.comparison;
        assert x.decoded()&&x.shortOffset&&x.sameFields&&x.offset==125;
        assert x.compare("5,8").startsWith("Совпало")&&x.compare("5.7").startsWith("Не ");
        assert x.compare("NaN").startsWith("Введи");
        BroadcastComparison.Session session=new BroadcastComparison.Session();
        session.observe(x,1000,1000);
        session.observe(x,89000,89000);
        assert session.unique==1 && session.repeats==1 && !session.eligible(x,91000);
        byte[] body=Arrays.copyOfRange(eight,11,31);
        body[2]=9;
        assert BroadcastComparison.decode(body,0,104).shortOffset;
        body[5]=105;
        session.observe(BroadcastComparison.decode(body,0,105),90000,90000);
        assert !session.eligible(x,90000);
        body[6]=3;
        assert BroadcastComparison.decode(body,0,873).lowByte;
        body[5]=0;
        assert !BroadcastComparison.decode(body,0,0).decoded();
        assert BroadcastComparison.decode(new byte[6],0,0)==null;
        byte[] damaged=eight.clone();damaged[13]=9;
        try {LinxFrame.parse(damaged,NAME,d);throw new AssertionError();}
        catch(IllegalArgumentException expected){assert d.comparison==null;}
        try {LinxFrame.parse(eight,"LinX-1111111111",d);throw new AssertionError();}
        catch(IllegalArgumentException expected){assert d.comparison==null;}
        System.out.println("PASS: comparison, 8 and corrupted 9, fallback, identity, CRC, replay, conflict, expiry");
        LinxFrame f=LinxFrame.parse(b,NAME,d);
        assert !d.comparison.shortOffset&&d.comparison.sameFields;
        assert d.status==0 && d.valid && d.quality==62;
        try {LinxFrame.parse(new byte[0],NAME,d);throw new AssertionError();}
        catch(IllegalArgumentException ex){assert d.describe().isEmpty();}
        assert f.mg==104 && f.minute==125;
        reject(b,"LinX-1234567891",null);
        for(int i=0;i<b.length;i++)reject(Arrays.copyOf(b,i),NAME,null);
        for(int i=11;i<31;i++)for(int j=0;j<8;j++){
            byte[] copy=b.clone();copy[i]^=1<<j;reject(copy,NAME,"суммы");
        }
        LinxFrame.Stream s=new LinxFrame.Stream();
        assert !s.accept(f,0,18000);
        assert !s.accept(f,2000,1000);
        assert s.accept(f,1000,1000);
        assert !s.accept(f,30000,30000) && s.seen==1000;
        assert s.visible(90999) && !s.visible(91000);
        assert s.accept(LinxFrame.parse(bytes("02010603021f1817ff59007e0000001f66803e54803a4e80360000579771ea10094c696e582d31323334353637383930"),NAME),92000,92000);
        assert !s.accept(f,94000,94000) && s.value==102;
        assert !s.accept(LinxFrame.parse(bytes("02010603021f1817ff59007e0000001f67803e54803a4e8036000078de2a5410094c696e582d31323334353637383930"),NAME),95000,95000);
        assert s.conflict && !s.visible(96000);
        assert !s.accept(LinxFrame.parse(bytes("02010603021f1817ff59007f0000001f6c803e54803a4e80360000513a4fd110094c696e582d31323334353637383930"),NAME),155000,155000);
        System.out.println("PASS: public status sample, LinX synthetic frames, 160 bit errors, truncation, identity, replay, expiry, conflict");
    }
}
