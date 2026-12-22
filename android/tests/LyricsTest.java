package cn.wanfeng.music;

public final class LyricsTest {
    public static void main(String[] args) {
        Lyrics lyrics=new Lyrics("[offset:+100]\r\n[ar:artist]\n[00:04.05][00:01.1]第一行\n[00:02.033]第二行\n[00:64]非法\n[00:07.00] ",
                "[00:01.000]First\n[00:10]Other");
        assert lyrics.times.size()==3;
        assert lyrics.at(999)==-1;
        assert lyrics.at(1000)==0;
        assert lyrics.at(1932)==0;
        assert lyrics.at(1933)==1;
        assert lyrics.at(3949)==1;
        assert lyrics.at(3950)==2;
        assert lyrics.lines.get(0).equals("第一行\nFirst");
        assert lyrics.lines.get(2).equals("第一行");
        assert new Lyrics("","").at(300)==-1;
        assert new Lyrics("[offset:-75]\n[01:02:3]start","").at(62375)==0;
        System.out.println("LyricsTest: 11 assertions passed");
    }
}
