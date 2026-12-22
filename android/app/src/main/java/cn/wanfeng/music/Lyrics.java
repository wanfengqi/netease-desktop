package cn.wanfeng.music;

import java.util.*;
import java.util.regex.*;

final class Lyrics {
    private static final Pattern STAMP=Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET=Pattern.compile("\\[offset:([+-]?\\d{1,7})\\]",Pattern.CASE_INSENSITIVE);
    final List<Integer> times=new ArrayList<>();
    final List<String> lines=new ArrayList<>();

    Lyrics(String text,String translation) {
        TreeMap<Integer,String> primary=parse(text);
        Map<Integer,String> extra=parse(translation);
        for (Map.Entry<Integer,String> e:primary.entrySet()) {
            String second=extra.get(e.getKey());
            times.add(e.getKey());
            lines.add(e.getValue()+(second==null||e.getValue().equals(second)?"":"\n"+second));
        }
    }
    private static TreeMap<Integer,String> parse(String text) {
        TreeMap<Integer,String> result=new TreeMap<>();
        Matcher m=OFFSET.matcher(text);
        int offset=m.find()?Integer.parseInt(m.group(1)):0;
        for (String line:text.split("\n")) {
            m=STAMP.matcher(line);
            String words=m.replaceAll("").trim();
            if (words.isEmpty()) continue;
            m.reset();
            while (m.find()) {
                String fraction=m.group(3);
                int ms=fraction==null?0:Integer.parseInt((fraction+"00").substring(0,3));
                int sec=Integer.parseInt(m.group(2));
                if (sec<60) result.put((Integer.parseInt(m.group(1))*60+sec)*1000+ms-offset,words);
            }
        }
        return result;
    }
    int at(int position) {
        int index=Collections.binarySearch(times,position);
        return index>=0?index:-index-2;
    }
}
