package com.arjun.shifthours;
import android.app.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;
import android.graphics.Color;

import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Screen {
    ShiftStore store;
    int historyLimit=20,periodKind=Period.WEEK;
    LocalDate anchor,exportFrom,exportTo,visibleDay;
    static final int PDF_REQUEST=72;
    Handler handler=new Handler(Looper.getMainLooper());
    Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,1000);}};
    DailyDial dial;
    Button goalButton;
    TextView tapIn,target,remaining,week,geoStatus,targetLabel;
    android.graphics.drawable.ClipDrawable weeklyProgress;
    View[] weekFill=new View[7];
    TextView[] weekValues=new TextView[7];
    Button action;
    ImageButton more;
    LinearLayout history;
    Period period;
    long lastActive=-1,observedGeoEvent=-1,lastMinute=-1;
    boolean wasWorking;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);store=new ShiftStore(this);anchor=LocalDate.now();
        int initial=getIntent().getIntExtra(DEST,TODAY);
        if(state!=null){
            initial=state.getInt("tab",TODAY);periodKind=state.getInt("kind",Period.WEEK);
            anchor=LocalDate.parse(state.getString("anchor",anchor.toString()));
            if(state.getString("exportFrom")!=null && state.getString("exportTo")!=null){
                exportFrom=LocalDate.parse(state.getString("exportFrom"));exportTo=LocalDate.parse(state.getString("exportTo"));
            }
        }
        shell(initial);show(initial);
    }
    @Override public void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(intent.hasExtra(DEST))show(intent.getIntExtra(DEST,TODAY));
    }
    @Override void navigate(int which){
        if(which==GEO)startActivity(new Intent(this,GeoActivity.class));
        else show(which);
    }
    void show(int dest){
        body.removeAllViews();selectTab(dest);visibleDay=LocalDate.now();scroll.scrollTo(0,0);
        lastActive=-1;lastMinute=-1;
        if(dest==SHEET){historyLimit=20;buildSheet();return;}
        LinearLayout tools=row();
        goalButton=button(ShiftMath.goalLabel(store.goal()),LAV,this::editGoal);
        goalButton.setTextSize(14);goalButton.setTextColor(MINT);
        goalButton.setBackground(surface(TINT,15));
        goalButton.setCompoundDrawablesRelative(null,null,glyph(R.drawable.i_edit,MINT,14),null);
        goalButton.setCompoundDrawablePadding(dp(5));
        goalButton.setTooltipText("Change shift length");
        tools.addView(goalButton);
        LinearLayout.LayoutParams widgetIcon=new LinearLayout.LayoutParams(dp(48),dp(48));
        widgetIcon.setMarginStart(dp(8));
        tools.addView(icon(R.drawable.i_widget,"Choose a home screen widget",()->WidgetGallery.show(this)),widgetIcon);
        titleRow("Shift Hours",visibleDay.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),tools);
        dial=new DailyDial(this);dial.setOnClickListener(v->editGoal());
        int screen=getResources().getConfiguration().screenHeightDp;
        LinearLayout.LayoutParams dialParams=new LinearLayout.LayoutParams(-1,dp(screen<700?202:screen<800?230:252));
        dialParams.topMargin=dp(14);body.addView(dial,dialParams);
        LinearLayout times=row();
        LinearLayout left=metric("Tap in","—",TEXT),right=metric("Target tap out","—",MINT);
        tapIn=metricText(left);target=metricText(right);targetLabel=(TextView)right.getChildAt(0);
        for(LinearLayout x:new LinearLayout[]{left,right})for(int j=0;j<2;j++)((TextView)x.getChildAt(j)).setGravity(Gravity.CENTER);
        flex(times,left,1,0);
        ImageView arrow=new ImageView(this);arrow.setImageDrawable(glyph(R.drawable.i_arrow,MUTED,20));times.addView(arrow);
        flex(times,right,1,0);add(body,times,12);
        remaining=label("",13,MUTED,false);remaining.setGravity(Gravity.CENTER);add(body,remaining,10);
        LinearLayout controls=row();
        action=button("Tap in",MINT,()->{
            boolean active=store.active()>0;
            if(active!=wasWorking){refresh();return;}
            long now=System.currentTimeMillis();
            if(active){long duration=now-store.active();store.stop(now);message("Shift saved · "+ShiftMath.duration(duration));}
            else store.start(now);
            sync();
        });
        action.setTextSize(17);action.setMinHeight(dp(54));flex(controls,action,1,0);
        more=icon(R.drawable.i_more,"Edit or discard current shift",this::activeOptions);
        LinearLayout.LayoutParams option=new LinearLayout.LayoutParams(dp(54),dp(54));option.setMarginStart(dp(10));controls.addView(more,option);
        add(body,controls,16);
        LinearLayout weekly=card(),head=row();
        flex(head,label("This week",17,TEXT,true),1,0);
        week=label("",14,MUTED,true);head.addView(week);add(weekly,head,0);
        FrameLayout track=new FrameLayout(this);track.setBackground(bg(LINE,4));
        weeklyProgress=new android.graphics.drawable.ClipDrawable(bg(MINT,4),Gravity.START,android.graphics.drawable.ClipDrawable.HORIZONTAL);
        View filled=new View(this);filled.setBackground(weeklyProgress);track.addView(filled,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout.LayoutParams trackParams=new LinearLayout.LayoutParams(-1,dp(6));trackParams.topMargin=dp(11);
        weekly.addView(track,trackParams);
        LinearLayout graph=row();
        for(int i=0;i<7;i++){
            LinearLayout column=col();column.setGravity(Gravity.CENTER_HORIZONTAL);
            boolean current=i==visibleDay.getDayOfWeek().getValue()-1;
            TextView hours=label("",compact()?10:11,current?MINT:MUTED,true);hours.setGravity(Gravity.CENTER);
            weekValues[i]=hours;add(column,hours,0);
            FrameLayout rail=new FrameLayout(this);rail.setBackground(bg(LINE,6));
            weekFill[i]=new View(this);weekFill[i].setBackground(bg(current?MINT:0xff8BA2C2,6));
            rail.addView(weekFill[i],new FrameLayout.LayoutParams(-1,0,Gravity.BOTTOM));
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(dp(15),dp(46));rp.topMargin=dp(6);column.addView(rail,rp);
            TextView name=label(new String[]{"M","T","W","T","F","S","S"}[i],12,current?MINT:MUTED,current);name.setGravity(Gravity.CENTER);add(column,name,6);
            flex(graph,column,1,0);
        }
        add(weekly,graph,12);
        weekly.setBackground(surface(CARD,20));weekly.setOnClickListener(v->{periodKind=Period.WEEK;anchor=LocalDate.now();show(SHEET);});add(body,weekly,18);
        geoStatus=label("",14,MUTED,true);geoStatus.setMinHeight(dp(52));geoStatus.setPadding(dp(12),dp(8),dp(12),dp(8));
        geoStatus.setBackground(surface(Color.TRANSPARENT,12));geoStatus.setGravity(Gravity.CENTER_VERTICAL);
        geoStatus.setCompoundDrawablesRelative(glyph(R.drawable.i_pin,MUTED,18),null,glyph(R.drawable.i_next,MUTED,16),null);
        geoStatus.setCompoundDrawablePadding(dp(8));geoStatus.setOnClickListener(v->navigate(GEO));add(body,geoStatus,5);
        refresh();
    }
    void activeOptions(){
        if(store.active()==0){refresh();return;}
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Current shift")
            .setItems(new String[]{"Edit tap-in time","Discard shift"},(dialog,i)->{
                if(i==0)editSession(-2,null);
                else confirm("Discard this shift?","This will remove the active shift from your totals.",()->store.discardActive());
            }).setNegativeButton("Cancel",null).show();styleDialog(d);
    }
    void sync(){
        Tracking.shiftChanged(this);
        ShiftWidget.updateAll(this);lastMinute=-1;
        if(tab==SHEET)refreshHistory();
        refresh();
    }
    void refresh(){
        long now=System.currentTimeMillis();GeoPrefs gp=new GeoPrefs(this);
        if(!visibleDay.equals(LocalDate.now())){anchor=LocalDate.now();show(tab);return;}
        if(tab==SHEET){
            if(observedGeoEvent!=gp.lastEventTime()||lastActive!=store.active())refreshHistory();
            return;
        }
        ShiftStore.Snapshot s=store.snapshot(now);
        boolean working=s.active>0,changed=s.active!=lastActive;
        dial.update(s.daily,working,s.goal);
        if(changed||lastMinute!=now/60000){
            put(goalButton,ShiftMath.goalLabel(s.goal));
            goalButton.setContentDescription("Shift length "+ShiftMath.goalLabel(s.goal)+". Change shift length");
            put(tapIn,ShiftWidget.time(this,s.start));
            String targetValue=ShiftWidget.time(this,s.target());
            if(s.start>0&&!local(s.start).toLocalDate().equals(local(s.target()).toLocalDate()))targetValue+=" +1";
            put(targetLabel,!working&&s.start>0?"Last target":"Target tap out");put(target,targetValue);
            String note;
            if(working)note=now>=s.target()?"Target reached · "+ShiftMath.duration(now-s.target())+" over":ShiftMath.duration(s.target()-now+59999)+" until target";
            else note=s.daily>0?(s.daily>=s.goal?"Daily goal reached":ShiftMath.duration(s.goal-s.daily+59999)+" left today"):"";
            remaining.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);put(remaining,note);
            put(action,working?"Tap out":"Tap in");more.setVisibility(working?View.VISIBLE:View.GONE);
            put(week,ShiftMath.duration(s.weekly)+" / 45h");
            weeklyProgress.setLevel(ShiftMath.progress(s.weekly,ShiftMath.WEEK_GOAL)*10);
            long[] days=Period.week(store.history(),s.active,now,ZoneId.systemDefault());
            for(int i=0;i<7;i++){
                long mins=days[i]/60000;
                String value=days[i]==0?"–":mins==0?"<1m":mins<60?mins+"m":mins%60==0?mins/60+"h":String.format(Locale.US,"%d:%02d",mins/60,mins%60);
                put(weekValues[i],value);
                weekValues[i].setContentDescription(java.time.DayOfWeek.of(i+1).getDisplayName(java.time.format.TextStyle.FULL,Locale.getDefault())+" "+ShiftMath.duration(days[i]));
                ViewGroup.LayoutParams p=weekFill[i].getLayoutParams();
                p.height=days[i]==0?0:Math.max(dp(3),Math.round(dp(46)*Math.min(1,days[i]/(float)s.goal)));weekFill[i].setLayoutParams(p);
            }
            lastMinute=now/60000;lastActive=s.active;wasWorking=working;
        }
        String geo=Tracking.active(gp)?GeoActivity.liveStatus(gp,now,false):gp.configured()?"Auto tracking paused · Resume":"Set up auto tracking";
        put(geoStatus,geo);
    }
    void buildSheet(){
        titleRow("Timesheet",null,null);
        LinearLayout filter=row();filter.setBackground(bg(CARD,15));filter.setPadding(dp(4),dp(4),dp(4),dp(4));
        for(int i=0;i<3;i++){
            final int k=i;boolean picked=k==periodKind;
            Button b=button(new String[]{"Week","Month","All shifts"}[i],LAV,()->{periodKind=k;anchor=LocalDate.now();show(SHEET);});
            b.setBackground(surface(picked?TINT:Color.TRANSPARENT,12));b.setTextColor(picked?MINT:MUTED);b.setSelected(picked);
            b.setTextSize(14);b.setMinHeight(dp(44));b.setMinimumHeight(dp(44));b.setPadding(dp(4),dp(6),dp(4),dp(6));flex(filter,b,1,0);
        }
        add(body,filter,18);
        history=col();add(body,history,12);refreshHistory();
    }
    void movePeriod(int dir){
        anchor=period.move(dir);historyLimit=20;refreshHistory();scroll.scrollTo(0,0);
    }
    String range(){
        if(periodKind==Period.ALL)return "All saved shifts";
        if(periodKind==Period.MONTH)return period.from.format(DateTimeFormatter.ofPattern("MMMM yyyy"));
        boolean match=period.from.getYear()==period.to.getYear();
        return period.from.format(DateTimeFormatter.ofPattern(match?"d MMM":"d MMM yyyy"))+" – "+period.to.format(DateTimeFormatter.ofPattern("d MMM yyyy"));
    }
    void refreshHistory(){
        if(tab!=SHEET)return;
        lastActive=store.active();observedGeoEvent=new GeoPrefs(this).lastEventTime();
        history.removeAllViews();List<ShiftMath.Interval> data=store.history();
        ZoneId zone=ZoneId.systemDefault();LocalDate today=LocalDate.now();
        period=new Period(periodKind,anchor,today,data,zone);
        if(periodKind!=Period.ALL){
            LinearLayout navRange=row();
            navRange.addView(icon(R.drawable.i_back,"Previous period",()->movePeriod(-1)));
            TextView title=label(range(),15,TEXT,true);title.setGravity(Gravity.CENTER);flex(navRange,title,1,0);
            ImageButton next=icon(R.drawable.i_next,"Next period",()->movePeriod(1));
            next.setEnabled(period.to.isBefore(today));next.setAlpha(next.isEnabled()?1f:.32f);
            navRange.addView(next);add(history,navRange,0);
        }
        TimesheetData report=new TimesheetData(data,lastActive,System.currentTimeMillis(),period.from,period.to,zone);
        LinearLayout summary=card();
        add(summary,small("COMPLETED HOURS"),0);
        LinearLayout metrics=row();flex(metrics,label(ShiftMath.duration(report.total),26,TEXT,true),1,0);
        int size=report.rows.size();metrics.addView(label(size+" shift"+(size==1?"":"s"),14,MUTED,false));add(summary,metrics,6);
        if(report.activeExcluded)add(summary,label("Your active shift counts after tap-out.",13,MUTED,false),10);
        LinearLayout tools=row();
        Button addShift=button("Add shift",MINT,()->editSession(-1,null)),export=button("Export PDF",LAV,this::chooseExport);
        if(!compact()){lead(addShift,R.drawable.i_plus,BG);lead(export,R.drawable.i_export,TEXT);}
        addShift.setGravity(Gravity.CENTER);export.setGravity(Gravity.CENTER);
        flex(tools,addShift,1,0);flex(tools,export,1,9);add(summary,tools,16);add(history,summary,12);
        if(size==0){TextView empty=label("No completed shifts in this period.",15,MUTED,false);empty.setGravity(Gravity.CENTER);add(history,empty,32);return;}
        String current="";LinearLayout section=null;
        for(int n=0;n<Math.min(size,historyLimit);n++){
            int index=report.sourceIndices.get(size-1-n);ShiftMath.Interval entry=data.get(index);
            ShiftMath.Interval portion=report.rows.get(size-1-n);
            LocalDate startDate=local(portion.start).toLocalDate(),endDate=local(portion.end).toLocalDate();
            String group=startDate.format(DateTimeFormatter.ofPattern("MMMM yyyy"));
            if(!group.equals(current)){
                current=group;add(history,label(group,17,TEXT,true),22);section=col();section.setBackground(bg(CARD,18));add(history,section,10);
            }else divider(section,0);
            LinearLayout item=row(),info=col();item.setPadding(dp(14),dp(15),dp(12),dp(15));item.setBackground(surface(Color.TRANSPARENT,16));
            String dates=startDate.format(DateTimeFormatter.ofPattern("EEE, d MMM"));
            String time=ShiftWidget.time(this,portion.start)+" – "+ShiftWidget.time(this,portion.end);
            if(!startDate.equals(endDate))time+=" ("+endDate.format(DateTimeFormatter.ofPattern("d MMM"))+")";
            add(info,label(dates,15,TEXT,true),0);add(info,label(time,13,MUTED,false),4);flex(item,info,1,0);
            if(portion.start!=entry.start||portion.end!=entry.end)add(info,label("Only hours in this period",12,GOLD,false),4);
            TextView duration=label(ShiftMath.duration(portion.end-portion.start),14,TEXT,true);
            duration.setCompoundDrawablesRelative(null,null,glyph(R.drawable.i_next,MUTED,16),null);duration.setCompoundDrawablePadding(dp(5));
            item.addView(duration);item.setOnClickListener(v->editSession(index,entry));
            item.setContentDescription("Edit shift, "+dates+", "+time+", "+duration.getText());add(section,item,0);
        }
        if(size>historyLimit)add(history,button("Show older shifts",LAV,()->{historyLimit+=20;refreshHistory();}),14);
    }
    void editGoal(){
        LinearLayout content=dialogBody();
        add(content,label("Sets your daily goal and the time from tap-in to target tap-out. Changes apply to an active shift too. The weekly goal stays at 45 hours.",14,MUTED,false),0);
        LinearLayout fields=row();add(content,fields,16);
        EditText[] values=new EditText[2];
        for(int i=0;i<2;i++){
            String title=i==0?"Hours":"Minutes";
            LinearLayout column=col();flex(fields,column,1,i==0?0:12);
            add(column,label(title,13,MUTED,true),0);
            EditText field=new EditText(this);values[i]=field;
            field.setTag(i==0?"hours":"minutes");field.setContentDescription(title);
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
            field.setTextColor(TEXT);field.setBackground(bg(INPUT,12));
            field.setTextSize(23);field.setGravity(Gravity.CENTER);field.setMinHeight(dp(54));
            field.setSelectAllOnFocus(true);
            field.setText(String.format(Locale.US,"%02d",i==0?store.goal()/ShiftMath.HOUR:store.goal()/60000%60));
            add(column,field,6);
        }
        TextView error=label("",13,GOLD,false);error.setVisibility(View.GONE);
        add(content,error,10);
        Button reset=link("Restore 9 hours",()->{values[0].setText("09");values[1].setText("00");error.setVisibility(View.GONE);});
        add(content,reset,6);
        ScrollView pane=new ScrollView(this);pane.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Shift length").setView(pane)
            .setNegativeButton("Cancel",null).setPositiveButton("Save",null).show();
        styleDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                int h=Integer.parseInt(values[0].getText().toString()),m=Integer.parseInt(values[1].getText().toString());
                if(store.setGoal(h,m)){
                    dialog.dismiss();sync();message("Shift length saved · "+ShiftMath.goalLabel(store.goal()));return;
                }
            }catch(NumberFormatException ignored){}
            error.setText("Enter 1 minute to 24 hours, with minutes between 00 and 59.");
            error.setVisibility(View.VISIBLE);
        });
    }
    void confirm(String title,String message,Runnable action){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null).setPositiveButton("Confirm",(d,w)->{action.run();sync();}).show();}
    private void message(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    private static final DateTimeFormatter DAY_FORMAT=DateTimeFormatter.ofPattern("EEE, dd MMM yyyy");
    private static final DateTimeFormatter TIME_FORMAT=DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FILE_DATE=DateTimeFormatter.ISO_LOCAL_DATE;
    private long millis(LocalDateTime time){return time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();}
    private LocalDateTime local(long ms){return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime();}
    private void datePicker(LocalDate current,Consumer<LocalDate> callback){
        DatePickerDialog picker=new DatePickerDialog(this,(view,y,m,d)->callback.accept(LocalDate.of(y,m+1,d)),current.getYear(),current.getMonthValue()-1,current.getDayOfMonth());
        picker.getDatePicker().setMaxDate(System.currentTimeMillis());picker.show();
    }
    private void timePicker(LocalTime current,Consumer<LocalTime> callback){
        new TimePickerDialog(this,(view,h,m)->callback.accept(LocalTime.of(h,m)),current.getHour(),current.getMinute(),true).show();
    }
    private LinearLayout dialogBody(){
        LinearLayout view=new LinearLayout(this);view.setOrientation(LinearLayout.VERTICAL);view.setPadding(dp(20),dp(10),dp(20),dp(12));return view;
    }
    private void dateTimeRow(LinearLayout box,String title,LocalDateTime[] times,int index,Runnable update){
        add(box,label(title,14,MUTED,true),10);
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        Button d=button(times[index].toLocalDate().format(DAY_FORMAT),LAV,()->datePicker(times[index].toLocalDate(),date->{
            LocalDate old=times[index].toLocalDate();
            times[index]=LocalDateTime.of(date,times[index].toLocalTime());
            if(index==0 && times.length>1)times[1]=times[1].plusDays(ChronoUnit.DAYS.between(old,date));
            update.run();
        }));
        Button t=button(times[index].toLocalTime().format(TIME_FORMAT),LAV,()->timePicker(times[index].toLocalTime(),time->{
            times[index]=LocalDateTime.of(times[index].toLocalDate(),time);update.run();
        }));
        d.setTag("date"+index);t.setTag("time"+index);d.setTextSize(12);t.setTextSize(15);
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-2,2);a.rightMargin=dp(8);
        row.addView(d,a);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));add(box,row,6);
    }
    private void editSession(int index,ShiftMath.Interval original){
        boolean active=index==-2, adding=index==-1;
        long activeOriginal=store.active();
        if(active && activeOriginal==0){message("No active session.");return;}
        LocalDate yesterday=LocalDate.now().minusDays(1);
        if(tab==SHEET&&period!=null&&period.to.isBefore(yesterday))yesterday=period.to;
        LocalDateTime[] values=active?new LocalDateTime[]{local(activeOriginal)}:adding?
            new LocalDateTime[]{yesterday.atTime(9,0),yesterday.atTime(18,0)}:
            new LocalDateTime[]{local(original.start),local(original.end)};
        LinearLayout box=dialogBody();TextView estimate=label("",14,MINT,true),error=label("",13,GOLD,true);
        Runnable update=()->{
            for(int i=0;i<values.length;i++){
                Button date=box.findViewWithTag("date"+i),time=box.findViewWithTag("time"+i);
                if(date!=null)date.setText(values[i].toLocalDate().format(DAY_FORMAT));
                if(time!=null)time.setText(values[i].toLocalTime().format(TIME_FORMAT));
            }
            long a=millis(values[0]),b=active?System.currentTimeMillis():millis(values[1]);
            estimate.setText(active?"Target tap out: "+ShiftWidget.time(this,a+store.goal()):b<=a?"Tap-out must be after tap-in.":"Duration: "+ShiftMath.duration(b-a));
            error.setText("");
        };
        dateTimeRow(box,"Tap in",values,0,update);
        if(!active)dateTimeRow(box,"Tap out",values,1,update);
        add(box,estimate,14);add(box,error,6);update.run();
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(active?"Edit active session":adding?"Add previous shift":"Edit session").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null);
        if(!active && !adding)builder.setNeutralButton("Delete",null);
        AlertDialog dialog=builder.create();dialog.show();styleDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            long now=System.currentTimeMillis(),start=millis(values[0]);
            String result=active?store.editActive(activeOriginal,start,now):adding?store.addShift(start,millis(values[1]),now):store.editShift(index,original,start,millis(values[1]),now);
            if(result!=null){error.setText(result);return;}
            if(!active&&tab==SHEET&&(adding||values[0].toLocalDate().isAfter(period.to)||values[1].toLocalDate().isBefore(period.from))){anchor=values[0].toLocalDate();historyLimit=20;}
            dialog.dismiss();sync();message(adding?"Shift added.":"Session updated.");
        });
        if(!active && !adding)dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->
            new AlertDialog.Builder(this).setTitle("Delete this session?").setMessage("Its hours will be removed from your totals.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                String result=store.deleteShift(index,original);
                if(result!=null){error.setText(result);return;}
                dialog.dismiss();sync();message("Session deleted.");
            }).show()
        );
    }
    private void chooseExport(){
        LocalDate today=LocalDate.now();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Export PDF timesheet")
            .setItems(new String[]{range(),"Custom date range"},(d,which)->{
                if(which==0)beginExport(period.from,period.to.isAfter(today)?today:period.to);
                else customDates();
            }).setNegativeButton("Cancel",null).show();styleDialog(dialog);
    }
    private void customDates(){
        LocalDate today=LocalDate.now();LocalDate[] range={today.withDayOfMonth(1),today};
        LinearLayout box=dialogBody();
        Button from=button("From: "+range[0].format(DAY_FORMAT),LAV,()->{}),to=button("To: "+range[1].format(DAY_FORMAT),LAV,()->{});
        from.setOnClickListener(v->datePicker(range[0],date->{range[0]=date;from.setText("From: "+date.format(DAY_FORMAT));}));
        to.setOnClickListener(v->datePicker(range[1],date->{range[1]=date;to.setText("To: "+date.format(DAY_FORMAT));}));
        add(box,from,0);add(box,to,8);TextView error=label("",13,GOLD,true);add(box,error,8);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Custom date range").setView(box).setNegativeButton("Cancel",null).setPositiveButton("Continue",null).create();
        dialog.show();styleDialog(dialog);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(range[1].isBefore(range[0])){error.setText("End date must be on or after start date.");return;}
            dialog.dismiss();beginExport(range[0],range[1]);
        });
    }
    private void beginExport(LocalDate from,LocalDate to){
        exportFrom=from;exportTo=to;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE,"ShiftHours_"+from.format(FILE_DATE)+"_to_"+to.format(FILE_DATE)+".pdf");
        try{startActivityForResult(intent,PDF_REQUEST);}catch(ActivityNotFoundException ex){message("No file picker is available on this phone.");}
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putInt("tab",tab);state.putInt("kind",periodKind);state.putString("anchor",anchor.toString());
        if(exportFrom!=null && exportTo!=null){state.putString("exportFrom",exportFrom.toString());state.putString("exportTo",exportTo.toString());}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PDF_REQUEST)return;
        LocalDate from=exportFrom,to=exportTo;exportFrom=null;exportTo=null;
        if(result!=RESULT_OK || data==null || data.getData()==null || from==null || to==null)return;
        Uri uri=data.getData();
        TimesheetData report=new TimesheetData(store.history(),store.active(),System.currentTimeMillis(),from,to,ZoneId.systemDefault());
        new Thread(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException("No output stream");
                new TimesheetPdf().write(report,out);
            }catch(Exception ex){runOnUiThread(()->message("Could not export PDF: "+ex.getMessage()));return;}
            runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Timesheet saved").setMessage(report.rows.size()+" completed sessions · "+ShiftMath.duration(report.total))
                .setNegativeButton("Done",null).setNeutralButton("Open",(d,w)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
                    catch(ActivityNotFoundException ex){message("No PDF viewer installed.");}
                }).setPositiveButton("Share",(d,w)->{
                    Intent share=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    share.setClipData(ClipData.newRawUri("Timesheet",uri));
                    startActivity(Intent.createChooser(share,"Share timesheet"));
                }).show());
        }).start();
    }
    @Override public void onResume(){super.onResume();Tracking.checkOnOpen(this);lastMinute=-1;refreshHistory();handler.removeCallbacks(tick);handler.post(tick);ShiftWidget.updateAll(this);}
    @Override public void onPause(){handler.removeCallbacks(tick);super.onPause();}
}
