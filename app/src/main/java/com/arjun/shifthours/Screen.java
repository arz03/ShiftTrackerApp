package com.arjun.shifthours;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Shared native components, sizing and navigation. */
abstract class Screen extends Activity {
    static final int BG=0xff0C1118, CARD=0xff171F29, INPUT=0xff101720, LINE=0xff2A3542,
        TEXT=0xffF2F6FB,MUTED=0xffA6B5C5,MINT=0xff79E7C1,LAV=0xffADBFFF,GOLD=0xffF7C47B,
        DANGER=0xffFF9896,TINT=0xff183732,SOFT=0xff212C39;
    static final int TODAY=0, SHEET=1, GEO=2;
    static final String DEST="destination";
    LinearLayout body,root,nav;
    ScrollView scroll;
    int tab;
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    boolean compact(){return getResources().getConfiguration().screenWidthDp<360||getResources().getConfiguration().fontScale>1.18f;}
    GradientDrawable bg(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    Drawable surface(int color,int r){
        return new RippleDrawable(ColorStateList.valueOf(color==MINT?0x24000000:0x20FFFFFF),bg(color,r),bg(Color.WHITE,r));
    }
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout card(){LinearLayout l=col();int n=dp(compact()?14:18);l.setPadding(n,n,n,n);l.setBackground(bg(CARD,20));return l;}
    void add(LinearLayout parent,View v,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);
    }
    void flex(LinearLayout parent,View v,float weight,int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,weight);p.setMarginStart(dp(gap));parent.addView(v,p);
    }
    void divider(LinearLayout parent,int top){
        View line=new View(this);line.setBackgroundColor(LINE);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,Math.max(1,dp(.65f)));p.topMargin=dp(top);parent.addView(line,p);
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setIncludeFontPadding(false);t.setFontFeatureSettings("tnum");t.setLineSpacing(dp(1),1f);return t;
    }
    TextView heading(String s){TextView t=label(s,28,TEXT,true);t.setLetterSpacing(-.035f);return t;}
    TextView small(String s){TextView t=label(s,11,MUTED,true);t.setLetterSpacing(.075f);return t;}
    void put(TextView v,String s){if(!s.contentEquals(v.getText()))v.setText(s);}
    Button button(String title,int kind,Runnable click){
        Button b=new Button(this);b.setStateListAnimator(null);b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setTextSize(15);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setText(title);b.setTextColor(kind==MINT?BG:kind==LAV?TEXT:kind);
        b.setBackground(surface(kind==MINT?MINT:SOFT,14));b.setPadding(dp(10),dp(10),dp(10),dp(10));
        b.setMinimumHeight(dp(48));b.setMinHeight(dp(48));b.setOnClickListener(v->click.run());return b;
    }
    Button link(String title,Runnable click){
        Button b=button(title,LAV,click);b.setTextColor(MINT);b.setBackground(surface(Color.TRANSPARENT,12));b.setTextSize(14);return b;
    }
    Drawable glyph(int id,int color,int size){
        Drawable d=getDrawable(id).mutate();d.setTint(color);d.setBounds(0,0,dp(size),dp(size));return d;
    }
    void lead(TextView t,int id,int color){
        t.setCompoundDrawablesRelative(glyph(id,color,19),null,null,null);t.setCompoundDrawablePadding(dp(8));t.setGravity(Gravity.CENTER_VERTICAL);
    }
    ImageButton icon(int res,String title,Runnable fn){
        ImageButton b=new ImageButton(this);b.setImageDrawable(glyph(res,TEXT,21));b.setContentDescription(title);
        b.setTooltipText(title);b.setMinimumHeight(dp(48));b.setMinimumWidth(dp(48));b.setPadding(dp(12),dp(12),dp(12),dp(12));
        b.setBackground(surface(CARD,15));b.setOnClickListener(v->fn.run());return b;
    }
    void shell(int initial){
        if(Build.VERSION.SDK_INT>=30&&Build.VERSION.SDK_INT<35)getWindow().setDecorFitsSystemWindows(false);
        root=col();root.setBackgroundColor(BG);setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            root.setOnApplyWindowInsetsListener((v,w)->{
                Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
            });root.requestApplyInsets();
        }
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
        body=col();body.setFocusableInTouchMode(true);
        int pad=Math.max(dp(compact()?16:20),(getResources().getDisplayMetrics().widthPixels-dp(560))/2);
        body.setPadding(pad,dp(18),pad,dp(24));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        divider(root,0);nav=row();nav.setPadding(dp(8),dp(4),dp(8),dp(5));add(root,nav,0);
        selectTab(initial);
    }
    void selectTab(int which){
        tab=which;nav.removeAllViews();
        int[] icons={R.drawable.i_clock,R.drawable.i_sheet,R.drawable.i_pin};
        String[] titles={"Today","Timesheet","Auto tracking"};
        for(int i=0;i<titles.length;i++){
            final int id=i;boolean picked=i==which;
            TextView v=label(titles[i],12,picked?MINT:MUTED,true);v.setGravity(Gravity.CENTER);
            v.setMinHeight(dp(60));v.setPadding(dp(3),dp(7),dp(3),dp(7));v.setSelected(picked);
            v.setCompoundDrawables(null,glyph(icons[i],picked?MINT:MUTED,22),null,null);
            v.setCompoundDrawablePadding(dp(4));v.setBackground(surface(picked?TINT:Color.TRANSPARENT,16));
            v.setOnClickListener(b->{if(tab==id)scroll.smoothScrollTo(0,0);else navigate(id);});flex(nav,v,1,2);
        }
    }
    abstract void navigate(int which);
    void titleRow(String title,String subtitle,View action){
        LinearLayout r=row(),titles=col();add(titles,heading(title),0);
        if(subtitle!=null)add(titles,label(subtitle,14,MUTED,false),4);
        flex(r,titles,1,0);if(action!=null)r.addView(action);add(body,r,0);
    }
    LinearLayout metric(String title,String value,int color){
        LinearLayout l=col();add(l,label(title,12,MUTED,false),0);TextView v=label(value,compact()?17:20,color,true);v.setTag("value");add(l,v,4);return l;
    }
    TextView metricText(LinearLayout m){return m.findViewWithTag("value");}
    void styleDialog(AlertDialog dialog){
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(new InsetDrawable(bg(CARD,24),dp(12)));
        for(int which:new int[]{-1,-2,-3}){
            Button b=dialog.getButton(which);
            if(b!=null){b.setTextColor(which==-1?MINT:which==-3?DANGER:MUTED);b.setAllCaps(false);}
        }
    }
}
