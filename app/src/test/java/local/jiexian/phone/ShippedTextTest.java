package local.jiexian.phone;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The UI and every model prompt are English. Chinese may appear only where it is deliberately
 * spoken in Cantonese or matched against what a caller, owner or older database contains.
 */
public class ShippedTextTest {
    private static final Pattern HAN=Pattern.compile("\\p{IsHan}");

    /** File name, then a pattern identifying the allowed line. */
    private static final String[][] ALLOWED={
            // Cantonese speech text
            {"CallLanguage.java","廣東話口語"},
            {"SocketVoiceEngine.java","return attempt==1\\?\"喂？"},
            {"Config.java","DEFAULT_GREETING_CANTONESE="},
            {"Config.java","template\\.replace\\(\"幫\\{name\\}接電話\""},
            // Input matching
            {"Config.java","compact\\.matches\\("},
            {"DoubaoLiveEngine.java","Pattern\\.compile\\("},
            {"DoubaoLiveEngine.java","^\\s*(\\+\\s*)?\"(\\||\\(\\?:)"},
            {"DoubaoLiveEngine.java","agent\\.matches\\("},
            {"OpenAiLiveEngine.java","replace\\('您','你'\\)"},
            {"PhoneService.java","case \"不需要直接挂\""},
            {"PhoneService.java","^\\s*\"挂断\",\"挂掉\""},
            {"QuickChips.java","Pattern\\.compile\\("},
            {"QuickChips.java","^\\s*(\\+\\s*)?\"(\\||\\(\\?i\\))"},
            {"QuickChips.java","private static final String (MENU|SALES|COLLECTION|FILLER)="},
            // Rows written by the upstream app
            {"Records.java","需要机主回电"},
            {"Records.java","CASE substr\\(note,-1\\) WHEN '是'"},
    };

    @Test public void shippedSourcesAndAssetsContainNoUnexpectedChinese()throws IOException{
        Path main=Paths.get("src/main");
        assertTrue("run from the app module",Files.isDirectory(main));
        List<String> unexpected=new ArrayList<>();
        Set<Integer> used=new HashSet<>();
        try(Stream<Path> files=Files.walk(main)){
            for(Path file:(Iterable<Path>)files.filter(Files::isRegularFile)::iterator){
                String name=file.getFileName().toString();
                if(!name.matches(".*\\.(java|kt|xml|txt|json|properties)"))continue;
                List<String> lines=Files.readAllLines(file,StandardCharsets.UTF_8);
                for(int i=0;i<lines.size();i++){
                    if(!HAN.matcher(lines.get(i)).find())continue;
                    boolean allowed=false;
                    for(int rule=0;rule<ALLOWED.length;rule++){
                        if(ALLOWED[rule][0].equals(name) && Pattern.compile(ALLOWED[rule][1]).matcher(lines.get(i)).find()){
                            used.add(rule);allowed=true;break;
                        }
                    }
                    if(!allowed)unexpected.add(file+":"+(i+1)+" "+lines.get(i).trim());
                }
            }
        }
        assertEquals("",String.join("\n",unexpected));
        for(int rule=0;rule<ALLOWED.length;rule++)assertTrue("stale allowlist entry: "+ALLOWED[rule][1],used.contains(rule));
    }
}
