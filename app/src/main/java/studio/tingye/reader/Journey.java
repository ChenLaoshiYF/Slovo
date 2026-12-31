package studio.tingye.reader;

import android.os.Bundle;
import android.widget.ScrollView;
import java.util.*;

/** One registry for routes, labels, fallback parents and restoration of calling tabs. */
final class Journey {
    static final class Page {
        final String name, parent;
        Page(String name,String parent){ this.name=name;this.parent=parent; }
        boolean root(){return parent==null;}
    }
    static final Map<String,Page> routes=new LinkedHashMap<>();
    private static void entry(String id,String title,String back){
        if(routes.put(id,new Page(title,back))!=null)throw new IllegalArgumentException(id);
    }
    static {
        entry("desk","学习",null);entry("home","今日斩词",null);entry("shelf","词库",null);
        entry("search","搜词",null);entry("atlas","我的",null);
        entry("detail","词条","search");entry("library","分类词库","shelf");entry("bookwords","词表","shelf");
        entry("settings","设置","atlas");entry("life","在俄生活","desk");entry("errors","易错辨析","desk");
        entry("portrait","我的粒子像","atlas");entry("quotes","俄语明信片","atlas");entry("keepsakes","收藏的明信片","quotes");
        entry("credits","摄影与书目","settings");entry("lab","专项练习","atlas");entry("memory","记忆曲线","atlas");
        entry("recent","最近练过","atlas");entry("assistant","学习助手","atlas");entry("updates","应用更新","settings");
        entry("reminder_settings","学习提醒","settings");entry("ai_settings","AI 与翻译","settings");
        entry("ai_translate","AI 译句","assistant");entry("role_chat","俄语对话","desk");
        entry(StudyText.PAGE,"文本精读","desk");entry("echo","回想练习","desk");
        for(int i=0;i<StudyDesk.MODULES.length;i++)entry(StudyDesk.MODULES[i],StudyDesk.TITLES[i],"desk");
    }
    static String normalize(String key){
        if("appearance".equals(key))return "settings";
        if("quiz".equals(key)||"done".equals(key))return "home";
        return routes.containsKey(key)?key:"desk";
    }
    String title(WordActivity a,String key){
        if(key.equals("bookwords"))return a.lex.book(a.listBook).title;
        if(key.equals("library"))return a.topics.title();
        if(key.equals(StudyText.PAGE))return a.texts.title();
        return routes.get(key).name;
    }
    // One stack per visit. Switching a primary tab closes the previous branch.
    private final ArrayList<String> parents=new ArrayList<>();
    private final Bundle positions=new Bundle();
    void save(Bundle out){out.putStringArrayList("navigation.stack",new ArrayList<>(parents));out.putBundle("navigation.y",positions);}
    void load(Bundle in){
        ArrayList<String> previous=in.getStringArrayList("navigation.stack");
        if(previous!=null)for(String s:previous)if(routes.containsKey(s))parents.add(s);
        Bundle b=in.getBundle("navigation.y");if(b!=null)positions.putAll(b);
    }
    private boolean restore;
    void enter(WordActivity a,String from,String to,boolean switchTab){
        restore=false;
        if(a.nav==null||!a.frosted||!routes.containsKey(from))return;
        if(to.equals(from)){if(switchTab&&a.scroll!=null)a.scroll.smoothScrollTo(0,0);return;}
        if(a.scroll!=null){
            positions.putInt(from,a.scroll.getScrollY());
            positions.putInt(from+".right",a.sideScroll.getScrollY());
        }
        int previous=parents.lastIndexOf(to);
        if(switchTab||routes.get(to).root()){
            parents.clear();restore=true;
        }else if(previous>=0){
            while(parents.size()>previous)parents.remove(parents.size()-1);
            restore=true;
        }else{
            if(parents.size()>=16)parents.remove(0);
            parents.add(from);
        }
    }
    String back(String key){
        if(!parents.isEmpty())return parents.get(parents.size()-1);
        Page p=routes.get(key);
        return p==null||p.root()?"desk":p.parent;
    }
    void restorePosition(WordActivity a,String key){
        if(!restore||!a.frosted||"home".equals(key)||"search".equals(key)||"role_chat".equals(key)||"detail".equals(key))return;
        final ScrollView v=a.scroll,r=a.sideScroll;
        final int y=positions.getInt(key),side=positions.getInt(key+".right");
        v.post(()->{if(a.scroll==v){v.scrollTo(0,y);r.scrollTo(0,side);}});
    }
}
