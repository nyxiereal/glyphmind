// SPDX-License-Identifier: GPL-3.0-only
// Exports the Apache-2.0 Kuromoji 0.9.0 dictionary without changing entry order.
import com.atilika.kuromoji.dict.*;
import com.atilika.kuromoji.ipadic.Tokenizer;
import com.atilika.kuromoji.trie.DoubleArrayTrie;
import com.atilika.kuromoji.util.ResourceResolver;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class ExportJapanese {
    static Object field(Object obj, String name) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(obj);
    }
    static void string(DataOutputStream out, String value) throws IOException {
        byte[] b = value.getBytes(StandardCharsets.UTF_8);
        out.writeShort(b.length); out.write(b);
    }
    static String reading(com.atilika.kuromoji.dict.Dictionary dict, int id) {
        String[] features = dict.getAllFeaturesArray(id);
        for (int n : new int[]{8, 7}) {
            if (n < features.length && !features[n].isBlank() && !features[n].equals("*")) return features[n];
        }
        return "";
    }
    static void entry(DataOutputStream out, com.atilika.kuromoji.dict.Dictionary d, int id, Map<String,Integer> readings) throws IOException {
        out.writeShort(d.getLeftId(id)); out.writeShort(d.getRightId(id));
        out.writeShort(d.getWordCost(id)); out.writeInt(readings.get(reading(d,id)));
    }
    public static void main(String[] args) throws Exception {
        if (args[0].equals("fixtures")) {
            Tokenizer tokenizer = new Tokenizer();
            List<String> output = new ArrayList<>();
            for (String line : Files.readAllLines(Path.of(args[1]))) {
                List<String> encoded = new ArrayList<>();
                for (var token : tokenizer.tokenize(line)) {
                    String r = token.getPronunciation();
                    if (r == null || r.isBlank() || r.equals("*")) r = token.getReading();
                    if (r == null || r.isBlank() || r.equals("*")) r = "";
                    encoded.add(Base64.getEncoder().encodeToString(token.getSurface().getBytes(StandardCharsets.UTF_8)) + ":" + Base64.getEncoder().encodeToString(r.getBytes(StandardCharsets.UTF_8)));
                }
                output.add(line + "\t" + String.join(" ",encoded));
            }
            Files.write(Path.of(args[2]),output); return;
        }
        ResourceResolver resolver = name -> Tokenizer.class.getResourceAsStream(name);
        DoubleArrayTrie trie = DoubleArrayTrie.newInstance(resolver);
        var known = TokenInfoDictionary.newInstance(resolver);
        var chars = CharacterDefinitions.newInstance(resolver);
        var unknown = UnknownDictionary.newInstance(resolver,chars,9);
        var costs = ConnectionCosts.newInstance(resolver);
        IntBuffer base=(IntBuffer)field(trie,"baseBuffer"), check=(IntBuffer)field(trie,"checkBuffer");
        CharBuffer tail=(CharBuffer)field(trie,"tailBuffer");
        boolean compact=(boolean)field(trie,"compact");
        TreeMap<String,int[]> surfaces=new TreeMap<>();
        for(int i=1;i<base.limit();i++) {
            int value=base.get(i);
            int endIndex = (compact ? 0 : i) + value + 1;
            if(value < 100000000 && (value <= 0 || endIndex >= check.limit() || check.get(endIndex) != i)) continue;
            int id=i;
            StringBuilder word=new StringBuilder();
            int node=id;
            while(node!=0) {
                int parent=check.get(node);
                word.append((char)(node-base.get(parent)-(compact?0:parent)));
                node=parent;
            }
            word.reverse();
            if(value>=100000000) {
                int j=value-100000000;
                while(tail.get(j)!=1) word.append(tail.get(j++));
            }
            String surface=word.toString();
            if(trie.lookup(surface)!=id) throw new AssertionError(surface);
            surfaces.put(surface,known.lookupWordIds(id));
        }
        int[][] definitions=(int[][])field(chars,"categoryDefinitions");
        TreeSet<String> sortedReadings=new TreeSet<>(); sortedReadings.add("");
        for(var ids:surfaces.values()) for(int id:ids) sortedReadings.add(reading(known,id));
        for(int cat=0;cat<definitions.length;cat++) for(int id:unknown.lookupWordIds(cat)) sortedReadings.add(reading(unknown,id));
        Map<String,Integer> readings=new HashMap<>();
        try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of(args[0]))))) {
            out.writeInt(0x474a5031); // GJP1
            out.writeInt(sortedReadings.size());
            for(String r:sortedReadings) { readings.put(r,readings.size()); string(out,r); }
            int size=(int)field(costs,"size");out.writeShort(size);
            for(int r=0;r<size;r++) for(int l=0;l<size;l++) out.writeShort(costs.get(r,l));
            out.writeByte(definitions.length);
            for(int cat=0;cat<definitions.length;cat++) {
                out.writeByte(definitions[cat][0]);out.writeByte(definitions[cat][1]);
                int[] ids=unknown.lookupWordIds(cat);out.writeShort(ids.length);
                for(int id:ids) entry(out,unknown,id,readings);
            }
            // Run-length encode ordered character categories, including DEFAULT mappings.
            List<int[]> runs=new ArrayList<>();
            for(int start=0;start<65536;) {
                int[] cats=chars.lookupCategories((char)start);int end=start+1;
                while(end<65536 && Arrays.equals(cats,chars.lookupCategories((char)end))) end++;
                int[] run=new int[cats.length+1];run[0]=end-start;System.arraycopy(cats,0,run,1,cats.length);runs.add(run);start=end;
            }
            out.writeInt(runs.size());
            for(int[] run:runs) {out.writeInt(run[0]);out.writeByte(run.length-1);for(int n=1;n<run.length;n++)out.writeByte(run[n]);}
            out.writeInt(surfaces.size());String previous="";
            for(var surface:surfaces.entrySet()) {
                String word=surface.getKey();int prefix=0;
                while(prefix<Math.min(previous.length(),word.length())&&previous.charAt(prefix)==word.charAt(prefix)) prefix++;
                out.writeShort(prefix);string(out,word.substring(prefix));out.writeShort(surface.getValue().length);
                for(int id:surface.getValue())entry(out,known,id,readings);
                previous=word;
            }
        }
        System.out.println(surfaces.size()+" surfaces, "+readings.size()+" readings");
    }
}
