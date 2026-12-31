// SPDX-License-Identifier: GPL-3.0-or-later
package app.aaps.linx;
public class HistoryTest {
    public static void main(String[] args) {
        History h=History.read("bad;1,a,2;0,60,120;");
        assert h.last()==null;
        assert h.add(1000,60,120);
        assert !h.add(2000,60,120);
        assert !h.add(900,61,120);
        assert h.add(61000,61,138);
        assert h.delta().startsWith("+1");
        assert h.add(181000,63,138);
        assert h.delta().isEmpty();
        assert History.read(h.encode()).encode().equals(h.encode());
        for(int i=64;i<1600;i++) assert h.add(1000+(i-60)*60000L,i,120);
        assert h.rows.size()==1440;
        assert h.add(200000000L,2000,120);
        assert h.rows.size()==1;
        System.out.println("PASS: history");
    }
}