// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public class DiagnosticTest {
    static byte[] sample(int status,int minute,int code){
        byte[] b=FrameTest.bytes("02010603021f1817ff59007d0000001f68803e54803a4e80360000e1d9a83210094c696e582d31323334353637383930");
        ByteBuffer p=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        p.putShort(11,(short)minute);
        b[13]=(byte)status;
        p.putShort(16,(short)(0x8000|code));
        b[18]=0;
        int seed=0;
        for(int i=11;i<27;i+=4)seed+=p.getInt(i);
        int crc=Integer.remainderUnsigned(seed,0x7fa777);
        for(int i=11;i<27;i++){
            crc^=b[i]<<24;
            for(int j=0;j<8;j++)crc=(crc<<1)^(crc<0?0x04c11db7:0);
        }
        p.putInt(27,crc);
        return b;
    }
    public static void main(String[] args){
        PacketStats stats=new PacketStats();
        LinxFrame.Diagnostics d=new LinxFrame.Diagnostics();
        for(int status:new int[]{0,8,9})for(int code:new int[]{0,104,600}){
            byte[] b=sample(status,125,code);
            try{
                LinxFrame.parse(b,FrameTest.NAME,d);
                assert status==0 && code!=0;
            }catch(IllegalArgumentException e){
                assert status!=0 || code==0;
                if(status!=0)assert e.getMessage().endsWith(" "+status);
            }
            assert d.status==status && d.valid && d.quality==0;
            assert d.comparison.decoded()==(code!=0);
            stats.observe(b,d);
        }
        assert stats.zero==3 && stats.eight==3 && stats.nine==3;
        assert stats.same==8 && stats.unreadable==3;
        for(int minute:new int[]{126,124}){
            byte[] b=sample(0,minute,104);
            LinxFrame.parse(b,FrameTest.NAME,d);
            stats.observe(b,d);
        }
        assert stats.advances==1 && stats.backwards==1 && stats.delta==-2;
        byte[] b=sample(9,125,0);
        byte[] two=Arrays.copyOf(b,b.length+4);
        System.arraycopy(new byte[]{3,-1,89,0},0,two,b.length,4);
        try{LinxFrame.parse(two,FrameTest.NAME,d);throw new AssertionError();}
        catch(IllegalArgumentException e){assert d.status==9;}
        stats.observe(two,d);
        assert stats.multi==1 && stats.layout.contains("ff/22*") && stats.layout.contains("ff/2+");
        assert !stats.report().contains("1234567890");
        for(int n=0;n<b.length;n++){
            byte[] cut=Arrays.copyOf(b,n);
            try{LinxFrame.parse(cut,FrameTest.NAME,d);throw new AssertionError();}
            catch(IllegalArgumentException e){stats.observe(cut,d);}
        }
        assert stats.truncated>0 && stats.unchecked==b.length && stats.nine==4;
        System.out.println("PASS: valid CRC 0/8/9, invalid code, minute changes, multiple blocks, truncation, privacy");
    }
}
