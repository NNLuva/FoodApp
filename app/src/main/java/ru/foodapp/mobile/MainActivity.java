package ru.foodapp.mobile;

import android.app.*;
import android.os.*;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import java.util.Calendar;
import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.content.res.XmlResourceParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.IOException;
import android.view.*;
import android.widget.*;
import java.util.Arrays;

public class MainActivity extends Activity {
    private FrameLayout root, sheet, grid, homeBody;
    private int statusHeight, centerY, homeOffset;
    private boolean verifying;
    private ScrollView feed;
    private View actions, eraseKey;
    private static final int SHEET_TOP = 420, INDICATOR_SPACE = 22;
    private FrameLayout panel, tiles, gripTouch, bannerBlock;
    private View island;
    private boolean islandHidden;
    private float gestureY,gestureX;
    private ValueAnimator breathing;
    private View grip;
    private GradientDrawable panelSurface;
    private float sheetProgress;
    private View homeDim, searchButton;
    private ScrollView sectionPage;
    private LinearLayout sectionStrips;
    private int currentSection;
    private final int[] pageImages={0,R.drawable.section_payments,R.drawable.section_personal,
        R.drawable.page_orders,R.drawable.section_help};
    private final FrameLayout[] sectionButtons=new FrameLayout[pageImages.length];
    private IslandHighlight selectionPill;
    private View homeFill;
    private boolean replayOnReturn, resumePendingSnap;
    private int savedSheetScroll;
    private static final float TAB_STEP=69.6f;
    private class IslandHighlight extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float reveal;
        IslandHighlight(){
            super(MainActivity.this);
            paint.setColor(color(R.color.nav_selected));
        }
        void setReveal(float fraction){reveal=fraction; invalidate();}
        @Override protected void onDraw(Canvas c){
            float width=getWidth()*reveal;
            float radius=Math.min(width,getHeight())/2f;
            c.drawRoundRect(0,0,width,getHeight(),radius,radius,paint);
        }
    }
    private final ImageView[] sectionIcons=new ImageView[pageImages.length];
    private final int[] navWhite={R.drawable.nav_home,R.drawable.nav_delivery,R.drawable.nav_heart,R.drawable.nav_orders,R.drawable.nav_help};
    private final int[] navBlue={R.drawable.nav_home_active,R.drawable.nav_delivery_active,R.drawable.nav_heart_active,R.drawable.nav_orders_active,R.drawable.nav_help_active};
    private final TextView[] sectionLabels=new TextView[pageImages.length];
    private int topInsetPx;
    private final android.view.animation.PathInterpolator sheetEase =
        new android.view.animation.PathInterpolator(.25f,0,.2f,1f);
    private int closedPanelHeight;
    private View surface;
    private final float[] cornerRadii=new float[8];
    private TextView greeting;
    private final BroadcastReceiver clockChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){refreshGreeting();}
    };
    private void refreshGreeting(){
        if(screen!=Screen.PIN || greeting==null)return;
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int id=R.string.greeting_night;
        if(hour>=5 && hour<12)id=R.string.greeting_morning;
        else if(hour>=12 && hour<18)id=R.string.greeting_day;
        else if(hour>=18 && hour<23)id=R.string.greeting;
        greeting.setText(id);
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter clock=new IntentFilter(Intent.ACTION_TIME_TICK);
        clock.addAction(Intent.ACTION_TIME_CHANGED);
        clock.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clockChanges,clock);
        if(breathing!=null && breathing.isPaused())breathing.resume();
        refreshGreeting();
    }
    @Override protected void onStop(){
        unregisterReceiver(clockChanges);
        if(breathing!=null && breathing.isRunning())breathing.pause();
        super.onStop();
    }
    private boolean sheetReady;
    private static final int CASHBACK_INTRO=0, CASHBACK_CATEGORIES=1, CASHBACK_FOLD=2;
    private static final int[] CASHBACK_IMAGES={R.drawable.widget_1,R.drawable.cashback_categories,R.drawable.cashback_fold};
    private int cashbackStage;
    private ImageView cashbackImage;
    private FrameLayout cashbackContent, cashbackIntroText, cashbackCategoryText;
    private ValueAnimator snap;
    private final Runnable startSnap = this::animateSheet;
    private float scale;
    private int height, selectedTab, entered;
    private String digits = "";
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final View[] dots = new View[4];
    private final boolean[] visible = new boolean[7];
    private final TextView[] values = new TextView[2];
    private boolean expanded, masked;
    private enum Screen { START, ENTRY, PIN, LOADING, HOME }
    private Screen screen;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Window window=getWindow();
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if(Build.VERSION.SDK_INT>=29)window.setNavigationBarContrastEnforced(false);
        root = new FrameLayout(this);
        setContentView(root);
        for (int i=0;i<7;i++) visible[i]=getPreferences(0).getBoolean("widget"+i,true);
        root.post(() -> {
            scale=root.getWidth()/384f;
            height=Math.round((root.getHeight()-root.getRootWindowInsets().getStableInsetBottom())/scale);
            int[] origin = new int[2];
            root.getLocationOnScreen(origin);
            topInsetPx = origin[1];
            statusHeight = Math.round(topInsetPx / scale);
            android.util.DisplayMetrics display = new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(display);
            centerY = Math.round((display.heightPixels / 2f - origin[1]) / scale);
            homeOffset = Math.max(-16, 34 - statusHeight);
            begin(Screen.START,R.color.start);
            timer.postDelayed(this::entry,ms(R.integer.start_hold_ms));
        });
    }
    @Override protected void onDestroy() { if(breathing!=null)breathing.cancel(); timer.removeCallbacksAndMessages(null); super.onDestroy(); }
    private int px(float n) { return Math.round(n*scale); }
    private int color(int id) { return getColor(id); }
    private void begin(Screen next,int bg) {
        for (int i=0;i<root.getChildCount();i++) root.getChildAt(i).clearAnimation();
        screen=next;
        root.removeAllViews();
        root.setBackgroundColor(color(bg));
        getWindow().setStatusBarColor(color(bg));
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }
    private void place(FrameLayout parent,View view,int x,int y,int w,int h) {
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(px(w),px(h));
        lp.leftMargin=px(x); lp.topMargin=px(y + (parent == homeBody ? homeOffset : 0));
        parent.addView(view,lp);
    }
    private GradientDrawable shape(int first,int last,int radius) {
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{color(first),color(last)});
        d.setCornerRadius(px(radius));
        return d;
    }
    private void fill(View v,int color,int radius) { v.setBackground(shape(color,color,radius)); }
    private FrameLayout box(FrameLayout p,int x,int y,int w,int h,int c,int r) {
        FrameLayout v=new FrameLayout(this); fill(v,c,r); v.setClipToOutline(true); place(p,v,x,y,w,h); return v;
    }
    private TextView label(FrameLayout p,String text,int size,int c,int x,int y,int w,int h) {
        TextView v=new TextView(this); v.setText(text); v.setTextColor(color(c));
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size)); v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false); v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        place(p,v,x,y,w,h); return v;
    }
    private int resource(String type,String name) { return getResources().getIdentifier(name,type,getPackageName()); }
    private String title(String key) { return getString(resource("string",key)); }
    private ImageView picture(FrameLayout p,int id,int x,int y,int w,int h,boolean crop) {
        ImageView v=new ImageView(this);
        v.setScaleType(crop?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
        v.setImageResource(id); place(p,v,x,y,w,h); return v;
    }
    private void entry() {
        begin(Screen.ENTRY,R.color.entry);
        picture(root,R.drawable.entry_logo,160,centerY-32,64,64,false).setContentDescription(getString(R.string.logo));
        timer.postDelayed(this::pin,ms(R.integer.logo_hold_ms));
    }
    private void pin() {
        begin(Screen.PIN,R.color.entry);
        digits=""; entered=0;
        int keys=Math.min(80,height/9);
        int top=Math.max(0, Math.min(height/10, 95-statusHeight));
        picture(root,R.drawable.pin_avatar,162,top,60,60,false);
        TextView name=label(root,getString(R.string.user_name),24,R.color.white,0,top+75,384,34);
        name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        greeting=label(root,"",16,R.color.muted,0,top+108,384,26);
        refreshGreeting();
        for(int i=0;i<4;i++) dots[i]=box(root,112+i*48,top+171,16,16,R.color.dot,8);
        for(int i=0;i<12;i++) {
            final int key=i;
            int x=24+i%3*112, y=height-12-(4-i/3)*keys;
            View v;
            if(i==11){
                FrameLayout hitArea=new FrameLayout(this);
                place(root,hitArea,x,y,112,keys);
                ImageView glyph=picture(hitArea,R.drawable.icon_erase,39,(keys-26)/2,34,26,false);
                glyph.setColorFilter(color(R.color.muted));
                hitArea.setContentDescription(getString(R.string.erase));
                hitArea.setVisibility(View.INVISIBLE);
                eraseKey=hitArea;
                v=hitArea;
            }else{
                String text=i==9?getString(R.string.exit):String.valueOf((i+1)%11);
                v=label(root,text,i==9?14:35,i==9?R.color.muted:R.color.white,x,y,112,keys);
            }
            v.setOnClickListener(view -> press(key));
        }
    }
    private void press(int key) {
        if(verifying)return;
        if(key==9){finish();return;}
        if(key==11){if(entered>0)digits=digits.substring(0,entered-1);}
        else digits+=String.valueOf((key+1)%11);
        entered=digits.length();
        eraseKey.setVisibility(entered==0 ? View.INVISIBLE : View.VISIBLE);
        for(int i=0;i<4;i++)fill(dots[i],i<entered?R.color.accent:R.color.dot,8);
        if(key != 11) pulse(new View[]{dots[entered-1]}, R.integer.digit_pulse_ms, .5f);
        if(entered != 4) return;
        if(!digits.equals("9999")){
            Toast.makeText(this,R.string.wrong,Toast.LENGTH_SHORT).show();
            pin();
            return;
        }
        verifying=true;
        timer.postDelayed(() -> {
            pulse(dots, R.integer.blue_pulse_ms, .3f);
            timer.postDelayed(() -> {
                for(View dot : dots) fill(dot,R.color.pin_success,8);
                pulse(dots, R.integer.green_pulse_ms, .34f);
                timer.postDelayed(this::loading, ms(R.integer.green_pulse_ms) + ms(R.integer.success_hold_ms));
            }, ms(R.integer.blue_pulse_ms));
        }, ms(R.integer.digit_pulse_ms) + ms(R.integer.before_blue_pulse_ms));
    }
    private long ms(int id) { return Math.max(0,getResources().getInteger(id)); }

    private void pulse(View[] targets, int durationId, float peak) {
        long duration=ms(durationId);
        if(duration==0)return;
        ValueAnimator animator=ValueAnimator.ofFloat(0,1);
        animator.setDuration(duration);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            float t=(float)a.getAnimatedValue();
            float phase=t<peak ? t/peak : (1-t)/(1-peak);
            float size=1f+.5f*(float)Math.sin(phase*Math.PI/2);
            for(View dot:targets){dot.setScaleX(size);dot.setScaleY(size);}
        });
        animator.start();
    }
    private void loading() {
        begin(Screen.LOADING,R.color.entry);
        View ring=new View(this){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                int accent=color(R.color.accent);
                paint.setShader(new SweepGradient(w/2f,h/2f,
                    new int[]{color(R.color.entry),accent},null));
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(w/12f);
                paint.setStrokeCap(Paint.Cap.ROUND);
            }
            @Override protected void onDraw(Canvas c){
                float inset=paint.getStrokeWidth()/2;
                c.drawArc(inset,inset,getWidth()-inset,getHeight()-inset,1,358,false,paint);
            }
        };
        ring.setContentDescription(getString(R.string.loading));
        place(root,ring,174,centerY-18,36,36);
        long turn=ms(R.integer.ring_turn_ms);
        if(turn>0){
            android.view.animation.RotateAnimation spin=new android.view.animation.RotateAnimation(
                -8,352,1,.5f,1,.5f);
            spin.setDuration(turn);
            spin.setRepeatCount(-1);
            spin.setInterpolator(new LinearInterpolator());
            ring.startAnimation(spin);
        }
        timer.postDelayed(this::home,ms(R.integer.loading_visible_ms));
    }
    private FrameLayout strip(FrameLayout p,int y,int h,int width) {
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        place(p,scroll,0,y,384,h);
        FrameLayout row=new FrameLayout(this); row.setMinimumWidth(px(width));
        scroll.addView(row);return row;
    }
    private void home() {
        cashbackStage=CASHBACK_INTRO;
        begin(Screen.HOME,R.color.home);
        expanded=false;
        Window window=getWindow();
        if(Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams attrs=window.getAttributes();
            attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attrs);
        }
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        window.setStatusBarColor(Color.TRANSPARENT);
        if(Build.VERSION.SDK_INT>=29)window.setStatusBarContrastEnforced(false);
        FrameLayout body=new FrameLayout(this);
        FrameLayout.LayoutParams bodyBounds=new FrameLayout.LayoutParams(-1,-1);
        bodyBounds.topMargin=topInsetPx;
        root.addView(body,bodyBounds);
        homeBody=body;
        View avatar=box(body,28,12,32,32,R.color.orange,16);
        avatar.setBackground(shape(R.color.orange,R.color.pink,16));
        icon(body,284,0,false);icon(body,332,0,true);
        FrameLayout tabs=strip(body,65,36,530);
        TextView[] items=new TextView[4];
        int tabX=16;
        for(int i=0;i<4;i++){
            final int n=i;
            items[i]=label(tabs,title("tab_"+(i+1)),14,R.color.white,tabX,0,121,33);
            tabX+=fitPill(items[i],R.integer.tab_pad_x,R.integer.tab_pad_y)+8;
            
            items[i].setOnClickListener(v->{items[selectedTab].setBackground(null);selectedTab=n;fill(v,R.color.card,9);});
        }
        FrameLayout cards=strip(body,114,205,742);
        for(int i=0;i<2;i++)card(cards,i);
        View first=box(body,158,332,32,4,R.color.white,2);
        View second=box(body,194,332,32,4,R.color.handle,2);
        ((HorizontalScrollView)cards.getParent()).setOnScrollChangeListener((v,x,y,oldX,oldY)->{
            boolean next=x>px(180);fill(first,next?R.color.handle:R.color.white,2);fill(second,next?R.color.white:R.color.handle,2);
        });
        FrameLayout chips=strip(body,356,42,477);
        int chipX=16;
        for(int i=0;i<3;i++){
            String text=title("chip_"+(i+1));
            TextView caption=label(chips,text,14,R.color.white,0,0,1,1);
            caption.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            chips.removeView(caption);
            int width=38+(int)Math.ceil(caption.getPaint().measureText(text)/scale)+16;
            int height=(int)Math.ceil(caption.getPaint().getFontSpacing()/scale)+2*getResources().getInteger(R.integer.chip_pad_y);
            FrameLayout chip=box(chips,chipX,0,width,height,R.color.chip,height/2);
            int[] chipIcons={R.drawable.chip_plus,R.drawable.chip_fire,R.drawable.chip_wave};
            int size=i==0?15:16;
            ImageView glyph=picture(chip,chipIcons[i],17,(height-size)/2,size,size,false);
            if(i==0)animatePlus(glyph,picture(chip,R.drawable.chip_plus_inner,17,(height-size)/2,size,size,false));
            place(chip,caption,38,0,width-54,height);
            if(i==1)box(chips,chipX+width-8,0,8,8,R.color.notice,4);
            chipX+=width+6;
        }
        homeDim=new View(this);
        homeDim.setBackgroundColor(color(R.color.sheet_scrim));
        homeDim.setAlpha(0);
        homeDim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(homeDim);
        feed=new ScrollView(this);
        feed.setVerticalScrollBarEnabled(false);
        feed.setOverScrollMode(View.OVER_SCROLL_NEVER);
        root.addView(feed);
        feed.setVisibility(View.INVISIBLE);
        FrameLayout sheetHost=new FrameLayout(this);
        feed.addView(sheetHost);
        sheet=new FrameLayout(this);
        place(sheetHost,sheet,0,0,384,1090);
        grid=new FrameLayout(this);sheet.addView(grid);
        actions=new FrameLayout(this);
        FrameLayout bar=(FrameLayout)actions;
        FrameLayout add=box(bar,16,0,190,40,R.color.handle,20);
        View plus=new View(this){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float middle=getWidth()/2f;
                pen.setColor(color(R.color.white));
                pen.setStrokeWidth(1.6f*scale);
                pen.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(scale,middle,getWidth()-scale,middle,pen);
                c.drawLine(middle,scale,middle,getHeight()-scale,pen);
            }
        };
        place(add,plus,18,12,16,16);
        TextView addLabel=label(add,getString(R.string.add),16,R.color.white,42,0,146,40);
        sizeIconPill(add,addLabel,42,16);
        addLabel.setGravity(Gravity.CENTER_VERTICAL);
        add.setContentDescription(getString(R.string.add));
        add.setOnClickListener(v->choose(true));
        pill(bar,getString(R.string.settings),256,0,112,()->choose(false));
        layoutSheet();
        new HomeIntro(body,tabs,items[selectedTab],cards,chips,first,second).start();
    }
    private float downX, downY;
    private boolean consumed, atTop;
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(screen==Screen.HOME && island!=null){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                gestureX=e.getX();gestureY=e.getY();
            }else if(e.getActionMasked()==MotionEvent.ACTION_MOVE && (currentSection!=0 || !consumed)){
                float move=e.getY()-gestureY;
                if(Math.abs(move)>ViewConfiguration.get(this).getScaledTouchSlop() && Math.abs(move)>Math.abs(e.getX()-gestureX)){
                    if(currentSection!=0)setIslandHidden(move>0);
                    else if(expanded && !atTop)setIslandHidden(move>0);
                    else if(sheetReady && !expanded && move>0)setIslandHidden(true);
                    gestureY=e.getY();gestureX=e.getX();
                }
            }
        }
        if(screen!=Screen.HOME || currentSection!=0 || feed==null)return super.dispatchTouchEvent(e);
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            downX=e.getX(); downY=e.getY(); consumed=false;
            atTop=feed.getScrollY()==0;
        }
        if(consumed)return true;
        float dy=e.getY()-downY;
        if(action==MotionEvent.ACTION_MOVE && Math.abs(dy)>ViewConfiguration.get(this).getScaledTouchSlop()
                && Math.abs(dy)>Math.abs(e.getX()-downX)
                && (!sheetReady || !expanded || sheetProgress<1 || (dy>0 && atTop))){
            MotionEvent cancel=MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel); cancel.recycle();
            consumed=true;
            if(sheetReady)requestSheet(dy<0);
            return true;
        }
        return super.dispatchTouchEvent(e);
    }
    private int closedSheetY(){return topInsetPx+px(SHEET_TOP+homeOffset);}
    private void requestSheet(boolean open){
        if(!sheetReady || expanded==open)return;
        feed.animate().cancel();
        boolean reversing=snap!=null;
        if(reversing)snap.cancel();
        timer.removeCallbacks(startSnap);
        expanded=open;
        if(reversing)animateSheet();
        else timer.postDelayed(startSnap,ms(R.integer.sheet_gesture_delay_ms));
    }
    private void animateSheet(){
        setIslandHidden(expanded);
        final float target=expanded?1f:0f;
        if(sheetProgress==target)return;
        snap=ValueAnimator.ofFloat(sheetProgress,target);
        long duration=ms(R.integer.sheet_snap_ms);
        snap.setDuration(Math.round(duration*Math.abs(target-sheetProgress)));
        snap.setInterpolator(new LinearInterpolator());
        snap.addUpdateListener(a->{
            sheetProgress=(float)a.getAnimatedValue();

            renderSheet();
        });
        snap.addListener(new android.animation.AnimatorListenerAdapter(){
            private boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a){cancelled=true;}
            @Override public void onAnimationEnd(android.animation.Animator a){
                snap=null;
                if(!cancelled && currentSection==0 && sheetProgress==target){
                    int tick=Build.VERSION.SDK_INT>=27?HapticFeedbackConstants.CLOCK_TICK:HapticFeedbackConstants.KEYBOARD_TAP;
                    feed.performHapticFeedback(tick);
                }
            }
        });
        snap.start();
    }
    private void renderSheet(){
        float t=sheetEase.getInterpolation(sheetProgress);
        if(sheetReady)feed.setTranslationY(closedSheetY()*(1f-t));
        homeDim.setAlpha(t);
        float extra=t*expandedSheetInset();
        tiles.setTranslationY(extra);
        bannerBlock.setTranslationY(extra);
        homeBody.setVisibility(t==1f?View.INVISIBLE:View.VISIBLE);
        float base=px(32);
        Arrays.fill(cornerRadii,0,4,base*(1f-t*t));
        Arrays.fill(cornerRadii,4,8,base);
        panelSurface.setBounds(0,0,px(384),px(closedPanelHeight)+Math.round(extra));
        panelSurface.setCornerRadii(cornerRadii);
        surface.invalidate();
        grip.setTranslationY((topInsetPx+Math.max(0,px(47-statusHeight))-px(14))*t);
        gripTouch.setTranslationY(grip.getTranslationY());
        actions.setTranslationY(px(32)+(topInsetPx+px(77-statusHeight)-px(32))*t);
        actions.setAlpha(t);
        actions.setVisibility(t==0?View.INVISIBLE:View.VISIBLE);
        actions.setImportantForAccessibility(t==1?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

    }
    private void setIslandHidden(boolean hidden){
        if(island==null || islandHidden==hidden)return;
        islandHidden=hidden;
        long duration=ms(R.integer.island_slide_ms);
        island.setVisibility(View.VISIBLE);
        island.setImportantForAccessibility(hidden?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        island.animate().translationY(hidden?dockBottom(root.getHeight())+px(65):0)
            .setDuration(duration).setInterpolator(sheetEase)
            .withEndAction(()->{if(islandHidden)island.setVisibility(View.INVISIBLE);}).start();
        searchButton.animate().translationY(hidden?px(76):0).setDuration(duration).setInterpolator(sheetEase).start();
    }

    private void sizeIconPill(FrameLayout pill,TextView label,int leading,int trailing){
        int width=(int)Math.ceil(label.getPaint().measureText(label.getText().toString()));
        int height=(int)Math.ceil(label.getPaint().getFontSpacing())+px(2*getResources().getInteger(R.integer.icon_pill_pad_y));
        ViewGroup.LayoutParams lp=pill.getLayoutParams();
        lp.width=px(leading+trailing)+width;lp.height=height;
        pill.setLayoutParams(lp);
        FrameLayout.LayoutParams textBounds=new FrameLayout.LayoutParams(width+1,-1);
        textBounds.leftMargin=px(leading);label.setLayoutParams(textBounds);
        FrameLayout.LayoutParams glyph=(FrameLayout.LayoutParams)pill.getChildAt(0).getLayoutParams();
        glyph.topMargin=(height-glyph.height)/2;
        pill.getChildAt(0).setLayoutParams(glyph);
    }

    private int fitPill(TextView text,int horizontal,int vertical){
        int x=px(getResources().getInteger(horizontal)), y=px(getResources().getInteger(vertical));
        text.setPadding(x,y,x,y);
        ViewGroup.LayoutParams lp=text.getLayoutParams();
        lp.width=ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.height=ViewGroup.LayoutParams.WRAP_CONTENT;
        text.setLayoutParams(lp);
        return (int)Math.ceil((text.getPaint().measureText(text.getText().toString())+2*x)/scale);
    }

    private void animatePlus(View outer,View inner){
        int[][] samples={getResources().getIntArray(R.array.plus_outer),getResources().getIntArray(R.array.plus_inner),
            getResources().getIntArray(R.array.plus_angle)};
        long period=ms(R.integer.plus_period_ms);
        if(period==0)return;
        breathing=ValueAnimator.ofFloat(0,samples[0].length);
        breathing.setDuration(period);
        breathing.setRepeatCount(ValueAnimator.INFINITE);
        breathing.setInterpolator(new LinearInterpolator());
        breathing.addUpdateListener(a->{
            float t=(float)a.getAnimatedValue();
            int i=(int)t % samples[0].length,j=(i+1)%samples[0].length;
            float f=t-(int)t;
            float ring=(samples[0][i]+f*(samples[0][j]-samples[0][i]))/100f;
            float cross=(samples[1][i]+f*(samples[1][j]-samples[1][i]))/100f;
            outer.setScaleX(ring);outer.setScaleY(ring);
            inner.setScaleX(cross);inner.setScaleY(cross);
            inner.setRotation((samples[2][i]+f*(samples[2][j]-samples[2][i]))/10f);
        });
        outer.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){breathing.cancel();}
        });
    }
    private void selectSection(int index){
        if(index==currentSection)return;
        if(currentSection==0){
            replayOnReturn=sheetReady && !expanded && snap==null && sheetProgress==0f && feed.getScrollY()==0;
            savedSheetScroll=feed.getScrollY();
            timer.removeCallbacks(startSnap);
            resumePendingSnap=sheetReady && snap==null && sheetProgress!=(expanded?1f:0f);
            if(snap!=null)snap.pause();
            if(sheetReady)feed.animate().cancel();
        }
        currentSection=index;
        selectionPill.setReveal(1f);
        homeFill.setVisibility(View.INVISIBLE);
        selectionPill.animate().translationX(positionSelectionPill(index))
            .setDuration(ms(R.integer.section_slide_ms))
            .setInterpolator(new android.view.animation.PathInterpolator(.25f,.05f,.25f,1f)).start();
        boolean home=index==0;
        if(home){
            if(sheetReady){
                feed.scrollTo(0,savedSheetScroll);
                if(replayOnReturn){
                    feed.setTranslationY(root.getHeight());
                    feed.animate().translationY(closedSheetY()).setDuration(ms(R.integer.sheet_rise_ms))
                        .setInterpolator(sheetEase).start();
                }else if(snap!=null && snap.isPaused())snap.resume();
                else if(resumePendingSnap)animateSheet();
            }
            sectionPage.setVisibility(View.GONE);
            sectionStrips.removeAllViews();
        }else{
            loadSectionImage(pageImages[index]);
            sectionStrips.setContentDescription(sectionButtons[index].getContentDescription());
            sectionPage.setVisibility(View.VISIBLE);
        }
        setIslandHidden(home && expanded);
        int accessibility=home?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;
        homeBody.setImportantForAccessibility(accessibility);
        feed.setImportantForAccessibility(accessibility);
        View decor=getWindow().getDecorView();
        int flags=decor.getSystemUiVisibility();
        int darkIcons=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if(Build.VERSION.SDK_INT>=26)darkIcons|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(home?flags & ~darkIcons:flags | darkIcons);
        for(int i=0;i<sectionButtons.length;i++){
            boolean selected=i==index;
            sectionButtons[i].setSelected(selected);
            sectionIcons[i].setImageResource(selected?navBlue[i]:navWhite[i]);
            sectionLabels[i].setTextColor(color(selected?R.color.nav_active:R.color.white));
        }
    }
    @Override public void onBackPressed(){
        if(screen==Screen.HOME && currentSection!=0)selectSection(0);
        else super.onBackPressed();
    }
    private float positionSelectionPill(int index){
        TextView title=sectionLabels[index];
        int width=Math.min(px(86),Math.max(px(30),(int)Math.ceil(title.getPaint().measureText(title.getText().toString())))
                +2*px(getResources().getInteger(R.integer.selection_pad_x)));
        int height=px(26+8)+(int)Math.ceil(title.getPaint().getFontSpacing())+2*px(getResources().getInteger(R.integer.selection_pad_y));
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)selectionPill.getLayoutParams();
        lp.width=width;lp.height=height;lp.topMargin=(px(64)-height)/2;
        selectionPill.setLayoutParams(lp);
        return px(45+TAB_STEP*index)-width/2f-lp.leftMargin;
    }

    private void loadSectionImage(int resourceId){
        sectionStrips.removeAllViews();
        sectionPage.scrollTo(0,0);
        // Decode in strips so that tall pages also render on GPUs with small texture limits.
        try(java.io.InputStream input=getResources().openRawResource(resourceId)){
            BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(input,false);
            try{
                int width=decoder.getWidth();
                int height=decoder.getHeight();
                int screenWidth=root.getWidth();
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inSampleSize=1;
                while(width/(2*options.inSampleSize)>=screenWidth)options.inSampleSize*=2;
                int stripHeight=1024*options.inSampleSize;
                for(int top=0;top<height;top+=stripHeight){
                    int bottom=Math.min(top+stripHeight,height);
                    ImageView strip=new ImageView(this);
                    strip.setScaleType(ImageView.ScaleType.FIT_XY);
                    strip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    strip.setImageBitmap(decoder.decodeRegion(new Rect(0,top,width,bottom),options));
                    float ratio=screenWidth/(float)width;
                    sectionStrips.addView(strip,-1,Math.round(bottom*ratio)-Math.round(top*ratio));
                }
            }finally{decoder.recycle();}
        }catch(IOException e){
            throw new IllegalStateException("Ошибка чтения PNG раздела",e);
        }
    }
    private int dockBottom(int screenHeight){
        int navigation=root.getRootWindowInsets().getStableInsetBottom();
        return Math.max(Math.max(px(39),navigation+px(12)),screenHeight-px(784.4f));
    }
    private class HomeIntro {
        final FrameLayout body, cardLoading, rowLoading;
        final View tabStrip, cards, chips, first, second;
        final TextView activeTab;
        final long shimmerStart=SystemClock.uptimeMillis();

        HomeIntro(FrameLayout body,FrameLayout tabs,TextView activeTab,FrameLayout cards,
                  FrameLayout chips,View first,View second){
            this.body=body;
            this.activeTab=activeTab;
            this.tabStrip=(View)tabs.getParent();
            this.cards=(View)cards.getParent();
            this.chips=(View)chips.getParent();
            this.first=first;
            this.second=second;
            cardLoading=box(body,16,114,352,200,R.color.card,16);
            loadingBlock(cardLoading,16,17,56,42,8);
            loadingBlock(cardLoading,88,20,192,13,5);
            loadingBlock(cardLoading,88,43,126,10,5);
            loadingBlock(cardLoading,16,74,185,39,10);
            loadingBlock(cardLoading,16,134,320,45,10);
            rowLoading=new FrameLayout(MainActivity.this);
            place(body,rowLoading,0,356,384,40);
            rowLoading.setTranslationY(-px(INDICATOR_SPACE));
            for(int i=0;i<6;i++)loadingBlock(rowLoading,16+i*68,0,62,38,19);
        }
        private void loadingBlock(FrameLayout parent,int x,int y,int w,int h,int radius){
            FrameLayout block=box(parent,x,y,w,h,R.color.skeleton,radius);
            View sheen=new View(MainActivity.this){
                final Paint paint=new Paint();
                final Matrix matrix=new Matrix();
                final LinearGradient gradient=new LinearGradient(-px(24),0,px(24),0,
                    new int[]{0,0x16ffffff,0},null,Shader.TileMode.CLAMP);
                final long cycle=ms(R.integer.shimmer_cycle_ms);
                @Override protected void onDraw(Canvas c){
                    if(cycle==0)return;
                    float t=((SystemClock.uptimeMillis()-shimmerStart)%cycle)/(float)cycle;
                    matrix.setTranslate(px(440)*t-px(x+24),0);
                    gradient.setLocalMatrix(matrix);
                    paint.setShader(gradient);
                    c.drawRect(0,0,getWidth(),getHeight(),paint);
                    postInvalidateOnAnimation();
                }
            };
            place(block,sheen,0,0,w,h);
        }
        private void start(){
            for(View v:new View[]{tabStrip,cards,chips,first,second,cardLoading,rowLoading,sheet})
                v.setVisibility(View.INVISIBLE);
            setWidgetImageAlpha(0);
            sectionPage=new ScrollView(MainActivity.this);
            sectionPage.setBackgroundColor(Color.WHITE);
            sectionPage.setPadding(0,topInsetPx,0,0);
            sectionStrips=new LinearLayout(MainActivity.this);
            sectionStrips.setOrientation(LinearLayout.VERTICAL);
            sectionStrips.setPadding(0,0,0,dockBottom(root.getHeight())+px(64));
            sectionPage.addView(sectionStrips,new ScrollView.LayoutParams(-1,-2));
            sectionPage.setClickable(true);
            if(sheetReady){
                feed.scrollTo(0,savedSheetScroll);
                if(replayOnReturn){
                    feed.setTranslationY(root.getHeight());
                    feed.animate().translationY(closedSheetY()).setDuration(ms(R.integer.sheet_rise_ms))
                        .setInterpolator(sheetEase).start();
                }else if(snap!=null && snap.isPaused())snap.resume();
                else if(resumePendingSnap)animateSheet();
            }
            sectionPage.setVisibility(View.GONE);
            root.addView(sectionPage,new FrameLayout.LayoutParams(-1,-1));
            FrameLayout dock=new FrameLayout(MainActivity.this);
            FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,px(126),Gravity.BOTTOM);
            bounds.bottomMargin=dockBottom(root.getHeight());
            root.addView(dock,bounds);
            root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                int inset=dockBottom(b-t);
                if(bounds.bottomMargin!=inset){bounds.bottomMargin=inset;dock.setLayoutParams(bounds);}
            });
            FrameLayout search=box(dock,145,14,94,40,R.color.white,20);
            GradientDrawable searchShape=shape(R.color.white,R.color.white,20);
            searchShape.setStroke(Math.max(1,px(.8f)),color(R.color.search_outline));
            search.setBackground(searchShape);
            searchButton=search;
            picture(search,R.drawable.nav_search,14,11,18,18,false);
            TextView searchText=label(search,getString(R.string.search),14,R.color.home,33,0,49,40);
            sizeIconPill(search,searchText,38,15);
            FrameLayout.LayoutParams searchBounds=(FrameLayout.LayoutParams)search.getLayoutParams();
            searchBounds.leftMargin=0;searchBounds.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
            search.setLayoutParams(searchBounds);
            FrameLayout bar=box(dock,8,62,368,64,R.color.nav_bar,32);
            island=bar;
            dock.setClipChildren(false);
            String[] titles=getResources().getStringArray(R.array.bottom_sections);
            int[] icons={R.drawable.nav_home,R.drawable.nav_delivery,R.drawable.nav_heart,
                R.drawable.nav_orders,R.drawable.nav_help};
            selectionPill=new IslandHighlight();
            place(bar,selectionPill,4,4,81,56);
            FrameLayout iconFill=null;
            for(int i=0;i<icons.length;i++){
                int x=Math.round(10+i*TAB_STEP);
                final int section=i;
                FrameLayout button=new FrameLayout(MainActivity.this);
                place(bar,button,x,4,70,56);
                sectionButtons[i]=button;
                button.setContentDescription(titles[i]);
                button.setSelected(i==0);
                button.setFocusable(true);
                button.setOnClickListener(v->selectSection(section));

                ImageView glyph=picture(button,icons[i],20,7,30,26,false);
                sectionIcons[i]=glyph;
                if(i==0){
                    iconFill=new FrameLayout(MainActivity.this);
                    place(button,iconFill,20,7,30,26);
                    picture(iconFill,navBlue[0],0,0,30,26,false);
                    homeFill=iconFill;
                }
                sectionLabels[i]=label(button,titles[i],11,i==0?R.color.nav_active:R.color.white,0,32,70,18);
                sectionLabels[i].setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            }
            selectionPill.setTranslationX(positionSelectionPill(0));
            search.setTranslationY(-px(8));
            search.animate().translationY(0).setDuration(ms(R.integer.search_settle_ms)).start();
            final FrameLayout ink=iconFill;
            final int side=px(27);
            Rect clip=new Rect(0,side,px(32),side);
            ink.setClipBounds(clip);
            // Start the clock on the first laid-out frame of the dock.
            dock.postOnAnimation(()->{
                ValueAnimator fill=ValueAnimator.ofInt(side,0);
                fill.setDuration(ms(R.integer.home_icon_fill_ms));
                fill.addUpdateListener(a->{
                    clip.top=(int)a.getAnimatedValue();
                    ink.setClipBounds(clip);
                    if(currentSection==0)selectionPill.setReveal(1f-clip.top/(float)side);
                });
                after(fill,this::showLoadingCard);
            });
        }
        private void after(ValueAnimator animator,Runnable next){
            animator.addListener(new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(android.animation.Animator a){
                    if(!isFinishing() && !isDestroyed())next.run();
                }
            });
            animator.start();
        }
        private void showLoadingCard(){
            tabStrip.setVisibility(View.VISIBLE);
            cardLoading.setVisibility(View.VISIBLE);
            rowLoading.setVisibility(View.VISIBLE);
            android.graphics.drawable.ClipDrawable fillBar=new android.graphics.drawable.ClipDrawable(
                shape(R.color.card,R.color.card,9),Gravity.LEFT,android.graphics.drawable.ClipDrawable.HORIZONTAL);
            activeTab.setBackground(fillBar);
            timer.postDelayed(()->{
                ValueAnimator fill=ValueAnimator.ofInt(0,10000);
                fill.setDuration(ms(R.integer.tab_fill_ms));
                fill.addUpdateListener(a->fillBar.setLevel((int)a.getAnimatedValue()));
                after(fill,this::raiseSheet);
            },ms(R.integer.tab_fill_delay_ms));
        }
        private void raiseSheet(){
            feed.setTranslationY(root.getHeight());
            sheet.setVisibility(View.VISIBLE);
            feed.setVisibility(View.VISIBLE);
            feed.animate().translationY(closedSheetY()-px(INDICATOR_SPACE))
                .setDuration(ms(R.integer.sheet_rise_ms))
                .setInterpolator(new android.view.animation.PathInterpolator(.42f,0f,.60f,1f))
                .withEndAction(this::showCard).start();
        }
        private void showCard(){
            // Swap both carousel pages and both indicators in the same UI transaction.
            cards.setVisibility(View.VISIBLE);
            first.setVisibility(View.VISIBLE);
            second.setVisibility(View.VISIBLE);
            rowLoading.setTranslationY(0);
            body.removeView(cardLoading);
            ValueAnimator shift=ValueAnimator.ofFloat(0,1);
            shift.setDuration(ms(R.integer.indicator_shift_ms));
            shift.setInterpolator(new android.view.animation.DecelerateInterpolator());
            shift.addUpdateListener(a->{
                float offset=px(INDICATOR_SPACE)*(1-(float)a.getAnimatedValue());

                feed.setTranslationY(closedSheetY()-offset);
            });
            shift.setStartDelay(ms(R.integer.sheet_settle_pause_ms));
            after(shift,this::loadWidgets);
        }
        private void setWidgetImageAlpha(float alpha){
            for(int i=0;i<tiles.getChildCount();i++){
                FrameLayout tile=(FrameLayout)tiles.getChildAt(i);
                View content=tile.getChildAt(0);
                if(content!=cashbackContent)content.setAlpha(alpha);
            }
        }
        private void loadWidgets(){
            showCashbackStage(CASHBACK_CATEGORIES);
            ValueAnimator images=ValueAnimator.ofFloat(0,1);
            images.setDuration(ms(R.integer.widget_images_ms));
            images.addUpdateListener(a->setWidgetImageAlpha((float)a.getAnimatedValue()));
            after(images,()->timer.postDelayed(()->{
                chips.setVisibility(View.VISIBLE);
                if(breathing!=null)breathing.start();
                showCashbackStage(CASHBACK_FOLD);
                body.removeView(rowLoading);
                sheetReady=true;
            },ms(R.integer.lower_row_wait_ms)));
        }
    }
    private void icon(FrameLayout p,int x,int y,boolean bell) {
        FrameLayout v=new FrameLayout(this);
        place(p,v,x,y,48,52);
        ImageView glyph=bell
            ? picture(v,R.drawable.icon_bell,13,17,21,21,false)
            : picture(v,R.drawable.icon_eye,12,19,24,16,false);
        glyph.setColorFilter(color(R.color.white));
        v.setContentDescription(getString(bell?R.string.notifications:R.string.hide));
        v.setOnClickListener(view->{
            if(bell)new AlertDialog.Builder(this).setTitle(R.string.notifications).setMessage(R.string.empty_notifications).setPositiveButton(android.R.string.ok,null).show();
            else{masked=!masked;for(int i=0;i<2;i++)values[i].setText(masked?"••••":title("card_"+(i+1)+"_value"));}
        });
    }
    private void card(FrameLayout parent,int index) {
        String key="card_"+(index+1)+"_";
        FrameLayout p=box(parent,16+index*360,0,352,200,R.color.card,16);
        FrameLayout thumb=box(p,16,17,56,42,R.color.thumb,8);
        picture(thumb,resource("drawable","card_"+(index+1)),0,0,56,42,true);
        label(p,title(key+"title"),16,R.color.white,90,14,208,26).setGravity(Gravity.CENTER_VERTICAL);
        TextView badge=label(p,title(key+"badge"),11,R.color.white,90,42,62,20);
        fitPill(badge,R.integer.badge_pad_x,R.integer.badge_pad_y);
        badge.setBackground(shape(R.color.orange,R.color.pink,4));
        ImageView menu=picture(p,R.drawable.icon_more,321,30,4,19,false);
        menu.setColorFilter(color(R.color.white));
        menu.setContentDescription(getString(R.string.more));
        values[index]=label(p,masked?"••••":title(key+"value"),29,R.color.white,17,81,310,48);
        values[index].setGravity(Gravity.CENTER_VERTICAL);
        for(int i=0;i<2;i++){
            TextView b=label(p,title(key+(i==0?"left":"right")),14,R.color.white,16+i*165,144,155,40);
            fill(b,R.color.button,8);
        }
    }
    private void pill(FrameLayout parent,String text,int x,int y,int w,Runnable click){
        TextView v=label(parent,text,16,R.color.white,x,y,w,40);fill(v,R.color.handle,20);
        fitPill(v,R.integer.tab_pad_x,R.integer.tab_pad_y);
        v.setOnClickListener(view->click.run());
    }
    private int expandedSheetInset(){return topInsetPx+Math.max(0,px(133-statusHeight-32));}
    private void addWidgetCaptions(FrameLayout[] widgets) {
        try (XmlResourceParser layout=getResources().getXml(R.xml.widget_captions)) {
            FrameLayout widget=null;
            for (int event=layout.next(); event!=XmlResourceParser.END_DOCUMENT; event=layout.next()) {
                if (event!=XmlResourceParser.START_TAG) continue;
                if ("widget".equals(layout.getName())) {
                    int index=layout.getAttributeIntValue(null,"number",0)-1;
                    widget=index>=0 && index<widgets.length ? widgets[index] : null;
                } else if (widget!=null && "line".equals(layout.getName())) {
                    FrameLayout layer=widget;
                    if(widget==cashbackContent){
                        layer=layout.getAttributeIntValue(null,"stage",1)==1 ? cashbackIntroText : cashbackCategoryText;
                    }
                    addWidgetCaption(layer,layout);
                }
            }
        } catch (IOException | XmlPullParserException e) {
            throw new IllegalStateException("Ошибка чтения widget_captions.xml",e);
        }
    }

    private void addWidgetCaption(FrameLayout widget,XmlResourceParser line) {
        float ratio=scale/3.75f; // Эталонная ширина макета 1440 px, сетки приложения 384.
        float x=line.getAttributeIntValue(null,"x",0)*ratio;
        float y=line.getAttributeIntValue(null,"y",0)*ratio;
        int width=Math.max(1,Math.round(line.getAttributeIntValue(null,"width",1)*ratio));
        float height=line.getAttributeIntValue(null,"height",1)*ratio;
        String text=line.getAttributeValue(null,"text");
        TextView caption=new TextView(this);
        caption.setText(text);
        caption.setTextColor(color(line.getAttributeResourceValue(null,"color",R.color.white)));
        String pill=line.getAttributeValue(null,"pill");
        if(pill!=null){
            boolean action="action".equals(pill);
            caption.setGravity(Gravity.CENTER);
            caption.setIncludeFontPadding(false);
            caption.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(action?16:12));
            caption.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            if(action)caption.setText(text+"\n"+line.getAttributeValue(null,"secondLine"));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2);
            lp.leftMargin=Math.round(x);lp.topMargin=Math.round(y);
            widget.addView(caption,lp);
            if(action){
                lp.width=px(138);lp.height=px(60);
                caption.setLayoutParams(lp);
            }else{
                fitPill(caption,R.integer.badge_pad_x,R.integer.badge_pad_y);
            }
            fill(caption,action?R.color.button:R.color.cashback_purple,action?12:4);
            if(action){
                TextView alert=label(widget,"!",14,R.color.white,0,0,20,20);
                fill(alert,R.color.notice,10);
                caption.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                    alert.setTranslationX(r-px(16));alert.setTranslationY(t-px(3));
                });
            }
            return;
        }
        caption.setSingleLine(true);
        caption.setIncludeFontPadding(false);
        caption.setGravity(line.getAttributeBooleanValue(null,"centered",false)
                ? Gravity.CENTER_HORIZONTAL | Gravity.TOP : Gravity.LEFT | Gravity.TOP);
        Paint paint=caption.getPaint();
        caption.setTextSize(TypedValue.COMPLEX_UNIT_PX,100);
        Rect ink=new Rect();
        paint.getTextBounds(text,0,text.length(),ink);
        float size=100*Math.min(height/Math.max(1,ink.height()),width/Math.max(1,paint.measureText(text)));
        caption.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
        paint.getTextBounds(text,0,text.length(),ink);
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(width,FrameLayout.LayoutParams.WRAP_CONTENT);
        bounds.leftMargin=Math.round(x);
        bounds.topMargin=Math.round(y+(height-ink.height())/2f-ink.top+paint.getFontMetricsInt().ascent);
        widget.addView(caption,bounds);
    }

    private void showCashbackStage(int stage) {
        cashbackStage=stage;
        if(cashbackContent==null)return;
        cashbackImage.setImageResource(CASHBACK_IMAGES[stage]);
        cashbackIntroText.setVisibility(stage==CASHBACK_INTRO ? View.VISIBLE : View.GONE);
        cashbackCategoryText.setVisibility(stage==CASHBACK_INTRO ? View.GONE : View.VISIBLE);
    }

    private void layoutSheet() {
        grid.removeAllViews();
        int slot=0;
        int rows=0;
        for(int i=0;i<6;i++)if(visible[i])slot++;
        rows=(slot+1)/2;
        int wideY=32+rows*158;
        int panelHeight=visible[6]?wideY+256:wideY+4;
        closedPanelHeight=panelHeight;
        panel=box(grid,0,0,384,panelHeight,R.color.panel_top,32);
        panel.setClipToOutline(false);
        panelSurface=shape(R.color.panel_top,R.color.panel_bottom,32);
        panel.setBackground(null);
        int fullHeight=px(panelHeight)+expandedSheetInset();
        panel.getLayoutParams().height=fullHeight;
        surface=new View(this){
            @Override protected void onDraw(Canvas canvas){panelSurface.draw(canvas);}
        };
        panel.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        grip=box(panel,172,14,40,4,R.color.handle,2);
        gripTouch=new FrameLayout(this);place(panel,gripTouch,130,0,124,32);
        gripTouch.setContentDescription(getString(R.string.widgets));
        gripTouch.setOnClickListener(v->requestSheet(!expanded));
        if(actions.getParent()!=null)((ViewGroup)actions.getParent()).removeView(actions);
        panel.addView(actions,new FrameLayout.LayoutParams(px(384),px(40)));
        tiles=new FrameLayout(this);place(panel,tiles,0,0,384,panelHeight);
        tiles.setClipChildren(false);
        FrameLayout[] widgetContents=new FrameLayout[visible.length];
        cashbackContent=null;
        cashbackImage=null;
        cashbackIntroText=null;
        cashbackCategoryText=null;
        slot=0;
        for(int i=0;i<6;i++)if(visible[i]){
            FrameLayout tile=box(tiles,16+182*(slot%2),32+158*(slot/2),170,146,R.color.card,24);
            widgetContents[i]=new FrameLayout(this);
            tile.addView(widgetContents[i],new FrameLayout.LayoutParams(-1,-1));
            if(i==0){
                cashbackContent=widgetContents[i];
                cashbackImage=picture(cashbackContent,CASHBACK_IMAGES[cashbackStage],0,0,170,146,true);
                cashbackIntroText=new FrameLayout(this);
                cashbackCategoryText=new FrameLayout(this);
                place(cashbackContent,cashbackIntroText,0,0,170,146);
                place(cashbackContent,cashbackCategoryText,0,0,170,146);
                showCashbackStage(cashbackStage);
            }else{
                picture(widgetContents[i],resource("drawable","widget_"+(i+1)),0,0,170,146,true);
            }
            slot++;
        }
        if(visible[6]){
            FrameLayout wide=box(tiles,16,wideY,352,240,R.color.card,24);
            widgetContents[6]=new FrameLayout(this);
            wide.addView(widgetContents[6],new FrameLayout.LayoutParams(-1,-1));
            picture(widgetContents[6],R.drawable.widget_wide,0,0,352,240,true);
        }
        addWidgetCaptions(widgetContents);
        android.graphics.drawable.Drawable products=getDrawable(R.drawable.banner);
        int bannerHeight=Math.round(384f*products.getIntrinsicHeight()/products.getIntrinsicWidth());
        FrameLayout banner=box(grid,0,panelHeight+11,384,bannerHeight,R.color.home,0);
        bannerBlock=banner;
        picture(banner,R.drawable.banner,0,0,384,bannerHeight,false);
        FrameLayout.LayoutParams size=(FrameLayout.LayoutParams)sheet.getLayoutParams();
        size.height=Math.max(px(panelHeight+11+bannerHeight+getResources().getInteger(R.integer.banner_footer))
            +dockBottom(root.getHeight())+expandedSheetInset(),root.getHeight());sheet.setLayoutParams(size);
        actions.setLayoutParams(new FrameLayout.LayoutParams(px(384),px(40)));
        renderSheet();
    }
    private void choose(boolean add) {
        String[] names=new String[7];
        for(int i=0;i<7;i++)names[i]=i==6?getString(R.string.wide_name):getString(R.string.widget_name,i+1);
        boolean[] picked=Arrays.copyOf(visible,7);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(add?R.string.add:R.string.settings);
        if(add){
            dialog.setItems(names,(d,i)->{visible[i]=true;saveWidgets();});
        }else{
            dialog.setMultiChoiceItems(names,picked,(d,i,checked)->picked[i]=checked);
            dialog.setPositiveButton(R.string.done,(d,i)->{System.arraycopy(picked,0,visible,0,7);saveWidgets();});
        }
        dialog.setNegativeButton(android.R.string.cancel,null).show();
    }
    private void saveWidgets(){
        android.content.SharedPreferences.Editor edit=getPreferences(0).edit();
        for(int i=0;i<7;i++)edit.putBoolean("widget"+i,visible[i]);
        edit.apply();layoutSheet();
    }
}
