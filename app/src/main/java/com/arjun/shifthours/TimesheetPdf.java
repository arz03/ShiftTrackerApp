package com.arjun.shifthours;

import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class TimesheetPdf {
    private static final int W=595,H=842, M=36, ROW_H=24, ROWS=22;
    private static final int INK=Color.rgb(20,30,45), MUTED=Color.rgb(91,108,129),
        NAVY=Color.rgb(16,24,39), GREEN=Color.rgb(14,116,78), PALE=Color.rgb(237,247,242),
        STRIPE=Color.rgb(244,247,251), WHITE=Color.WHITE;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private void text(Canvas c,String text,float x,float y,int size,int color,boolean bold){
        p.setColor(color);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));p.setTextAlign(Paint.Align.LEFT);
        c.drawText(text,x,y,p);
    }
    private void right(Canvas c,String text,float x,float y,int size,int color,boolean bold){
        p.setColor(color);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(text,x,y,p);p.setTextAlign(Paint.Align.LEFT);
    }
    private void rect(Canvas c,float a,float b,float d,float e,int color){p.setColor(color);c.drawRect(a,b,d,e,p);}
    public void write(TimesheetData report,OutputStream out)throws IOException{
        DateTimeFormatter date=DateTimeFormatter.ofPattern("dd MMM yyyy",Locale.ENGLISH);
        DateTimeFormatter stamp=DateTimeFormatter.ofPattern("dd MMM yyyy  HH:mm",Locale.ENGLISH).withZone(report.zone);
        int pages=Math.max(1,(report.rows.size()+ROWS-1)/ROWS);
        PdfDocument pdf=new PdfDocument();
        try{
            for(int page=0;page<pages;page++){
                PdfDocument.Page sheet=pdf.startPage(new PdfDocument.PageInfo.Builder(W,H,page+1).create());
                Canvas c=sheet.getCanvas();c.drawColor(WHITE);
                rect(c,0,0,W,104,NAVY);
                text(c,"SHIFT HOURS",M,30,11,Color.rgb(110,231,183),true);
                text(c,"Work timesheet",M,62,27,WHITE,true);
                text(c,report.from.format(date)+"  -  "+report.to.format(date),M,85,12,WHITE,false);
                rect(c,M,119,W-M,178,PALE);
                text(c,"TOTAL WORKED",M+14,137,10,GREEN,true);
                text(c,ShiftMath.duration(report.total),M+14,163,22,INK,true);
                right(c,report.rows.size()+" completed session"+(report.rows.size()==1?"":"s"),W-M-14,148,12,INK,true);
                right(c,report.zone.getId(),W-M-14,164,10,MUTED,false);
                text(c,"Completed sessions only; times clipped to the selected dates.",M,196,10,MUTED,false);
                if(report.activeExcluded)text(c,"An ongoing shift is excluded until you tap out.",M,210,10,GREEN,true);
                int header=225;
                rect(c,M,header,W-M,header+24,NAVY);
                text(c,"#",M+10,header+16,10,WHITE,true);
                text(c,"TAP IN",M+40,header+16,10,WHITE,true);
                text(c,"TAP OUT",M+213,header+16,10,WHITE,true);
                right(c,"DURATION",W-M-10,header+16,10,WHITE,true);
                int from=page*ROWS,to=Math.min(report.rows.size(),from+ROWS);
                for(int i=from;i<to;i++){
                    int y=header+24+(i-from)*ROW_H;
                    if(i%2==0)rect(c,M,y,W-M,y+ROW_H,STRIPE);
                    ShiftMath.Interval r=report.rows.get(i);
                    text(c,Integer.toString(i+1),M+10,y+16,10,MUTED,false);
                    text(c,stamp.format(Instant.ofEpochMilli(r.start)),M+40,y+16,11,INK,false);
                    text(c,stamp.format(Instant.ofEpochMilli(r.end)),M+213,y+16,11,INK,false);
                    right(c,ShiftMath.duration(r.end-r.start),W-M-10,y+16,11,INK,true);
                }
                if(report.rows.isEmpty())text(c,"No completed shifts in this period.",M+10,header+48,12,MUTED,false);
                // ROWS is chosen to keep the last data row and footer on the page.
                right(c,"Page "+(page+1)+" / "+pages,W-M,H-17,10,MUTED,false);
                pdf.finishPage(sheet);
            }
            pdf.writeTo(out);
        }finally{pdf.close();}
    }
}
