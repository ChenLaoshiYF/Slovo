package studio.tingye.reader;

import android.content.*;
import android.net.*;
import android.view.*;
import android.widget.*;
import static studio.tingye.reader.PaperActivity.*;

/** Window-scoped feedback. Network loss never blocks the bundled dictionary. */
final class WorkspaceState {
    private final WordActivity a;
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback callback;
    private boolean offline;
    private View notice, replacement;
    private java.util.List<View> hidden;
    private final Runnable expire=this::clearNotice;
    WorkspaceState(WordActivity host){ a=host; }
    boolean offline(){return offline;}
    void start(){
        if(BuildConfig.OPPO_OFFLINE || callback!=null)return;
        cm=a.getSystemService(ConnectivityManager.class);
        if(cm==null)return;
        callback=new ConnectivityManager.NetworkCallback(){
            private void changed(){ a.ui.post(()->{if(callback==this)sync();}); }
            @Override public void onAvailable(Network network){changed();}
            @Override public void onLost(Network network){changed();}
            @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities c){changed();}
        };
        try{cm.registerDefaultNetworkCallback(callback);sync();}
        catch(RuntimeException unavailable){callback=null;}
    }
    void stop(){
        clearNotice();
        if(callback!=null)try{cm.unregisterNetworkCallback(callback);}catch(RuntimeException ignored){}
        callback=null;
    }
    void sync(){
        if(cm==null)return;
        try{
            NetworkCapabilities n=cm.getNetworkCapabilities(cm.getActiveNetwork());
            offline=n==null || !n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }catch(SecurityException unavailable){return;}
        refresh();
    }
    void refresh(){
        if(a.shell==null)return;
        View flag=a.shell.findViewWithTag("workbench.offline");
        if(flag!=null)flag.setVisibility(offline?View.VISIBLE:View.GONE);
        for(String tag:new String[]{"updates.download","updates.notes","readings.fetch","cloud.translate","cloud.balance","cloud.dashboard"}){
            View v=a.shell.findViewWithTag(tag);
            if(v!=null)enabled(v,!offline&&!v.isActivated());
        }
        for(CourseModels.Pack p:CourseModels.Pack.values()){
            View model=a.shell.findViewWithTag("download."+p.id);
            if(model!=null)enabled(model,!offline);
        }
        View note=a.shell.findViewWithTag("network.note");
        if(note!=null)note.setVisibility(offline?View.VISIBLE:View.GONE);
    }
    static void enabled(View v,boolean on){
        v.setEnabled(on);
        v.setFocusable(on);
        v.setAlpha(on?1f:.62f);
    }
    static void invalid(EditText field,String message){
        field.requestFocus();
        if(!(field.getParent() instanceof LinearLayout))return;
        LinearLayout host=(LinearLayout)field.getParent();
        String tag="field.warning."+System.identityHashCode(field);
        TextView warning=host.findViewWithTag(tag);
        if(warning==null){
            TextView label=new TextView(field.getContext());
            label.setTextSize(13);label.setTextColor(ink);
            label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            label.setTag(tag);
            host.addView(label,host.indexOfChild(field)+1,new LinearLayout.LayoutParams(-1,-2));
            field.addTextChangedListener(new android.text.TextWatcher(){
                public void onTextChanged(CharSequence s,int a,int b,int c){label.setVisibility(View.GONE);}
                public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                public void afterTextChanged(android.text.Editable e){}
            });
            warning=label;
        }
        warning.setText(message);warning.setVisibility(View.VISIBLE);
    }
    void clearNotice(){
        a.ui.removeCallbacks(expire);
        if(notice!=null && notice.getParent() instanceof ViewGroup)((ViewGroup)notice.getParent()).removeView(notice);
        notice=null;
    }
    void notice(String message){
        clearNotice();
        if(a.shell==null||!a.shell.isAttachedToWindow()||a.isFinishing()||a.isDestroyed())return;
        LinearLayout row=a.box(false);
        row.setTag("workbench.notice");row.setBackgroundColor(panel);
        a.pad(row,12,0,8,0);
        TextView t=a.txt(message,13,ink,false);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        a.pad(t,0,6,8,6);a.wide(row,t);
        TextView close=a.txt("关闭",12,blue,true);
        close.setGravity(Gravity.CENTER);a.touchAction(close,this::clearNotice);
        row.addView(close,a.dp(48),a.dp(32));
        a.shell.addView(row,1,new LinearLayout.LayoutParams(-1,-2));
        notice=row;
        a.ui.postDelayed(expire,Math.max(3200,Math.min(9000,message.length()*180L)));
    }
    void reset(){clearNotice();replacement=null;hidden=null;}
    void inline(LinearLayout host,String state,String message,String action,Runnable run){
        LinearLayout card=a.box(true);card.setTag("state."+state);
        Workbench.band(a,card,state.equals("loading")?"正在读取":state.equals("empty")?"暂无内容":"操作未完成","");
        TextView text=a.txt(message,13,ink,false);
        text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        a.pad(text,8,8,8,8);a.add(card,text,-2);
        if(run!=null){
            LinearLayout line=a.box(false);a.pad(line,8,0,8,8);
            View cmd=a.action(action,0,true,run);cmd.setTag("state.action");
            line.addView(cmd,-2,-2);a.add(card,line,-2);
        }
        a.add(host,card,-2);
    }
    String subject(){
        switch(a.screen){
            case "desk":return "今日任务";
            case "home":return "本轮单词";
            case "course":return "关卡目录";
            case "readings":return "读本篇目";
            case "radio":return "听力节目单";
            case "puzzle":return "拼句练习";
            case "cases":return "格与例句";
            case "search":return "本机词典";
            case "shelf":return "词书目录";
            case "bookwords":return "本书词表";
            case "life":return "场景例句";
            case "role_chat":return "当前角色的对话";
            case "recent":return "近期练习记录";
            case "memory":return "复习数据";
            case "portrait":return "学习特征";
            case "atlas":return "学习记录";
            case "detail":return "单词释义";
            case "ai_translate":return "译文";
            case "ai_settings":return "模型配置";
            case "reminder_settings":return "提醒设置";
            case "assistant":return "学习建议";
            case "keepsakes":return "收藏的句子";
            case "updates":return "新版信息";
            default:return a.header;
        }
    }
    void showState(String mode){
        String id=a.screen;
        if(mode.equals("loading"))replace(mode,"正在读取"+subject()+"…",null);
        else if(mode.equals("empty"))replace(mode,"暂时没有可显示的"+subject()+"。",()->a.show(id.equals("desk")?"shelf":"desk"));
        else replace("error",subject()+"读取失败。请重试或切换栏目。",()->a.show(id));
    }
    // Used when the primary dataset cannot be rendered. Keep navigation reachable.
    void replace(String state,String message,Runnable retry){
        clearNotice();
        if(replacement!=null)restore();
        if(a.shell==null)return;
        a.closeDirectory();
        a.hideKeys();
        LinearLayout page=a.box(true);a.pad(page,12,8,12,8);
        ScrollView container=new ScrollView(a);container.addView(page);
        container.setTag("state.page");
        int first=a.shell.indexOfChild(a.bar)+1;
        int bottom=a.shell.getChildCount();
        View status=a.shell.findViewWithTag("workbench.status");
        if(status!=null)bottom=a.shell.indexOfChild((View)status.getParent())-1;
        hidden=new java.util.ArrayList<>();
        LinearLayout work=(LinearLayout)a.scroll.getParent();
        boolean keepDirectory=a.docked() && a.shell.findViewWithTag("toggle.tree")!=null;
        for(int i=first;i<bottom;i++){
            View v=a.shell.getChildAt(i);
            if(keepDirectory && v==work.getParent())continue;
            if(v!=a.nav && v.getVisibility()==View.VISIBLE && v.getLayoutParams().height!=1){
                hidden.add(v);v.setVisibility(View.GONE);
            }
        }

        if(keepDirectory){
            View toggle=a.shell.findViewWithTag("toggle.properties");
            enabled(toggle,false);
            for(int i=work.indexOfChild(a.scroll);i<work.getChildCount();i++){
                View child=work.getChildAt(i);
                if(child.getVisibility()==View.VISIBLE){hidden.add(child);child.setVisibility(View.GONE);}
            }
            work.addView(container,new LinearLayout.LayoutParams(0,-1,1));
        }else a.shell.addView(container,bottom,new LinearLayout.LayoutParams(-1,0,1));
        replacement=container;
        inline(page,state,message,state.equals("empty")?(a.screen.equals("desk")?"打开词库":"返回学习"):"重试",retry);
        if(status instanceof TextView)((TextView)status).setText(state.equals("loading")?"读取中":state.equals("empty")?"暂无内容":"读取失败");
    }
    void restore(){
        if(replacement==null)return;
        for(View v:hidden)v.setVisibility(View.VISIBLE);
        ((ViewGroup)replacement.getParent()).removeView(replacement);
        View toggle=a.shell.findViewWithTag("toggle.properties");
        if(toggle!=null)enabled(toggle,true);
        replacement=null;hidden=null;Workbench.refresh(a);
    }
}
