package com.adri.homelauncher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.app.WallpaperManager
import android.widget.*
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {
    private val hostId = 4312
    private lateinit var host: AppWidgetHost
    private lateinit var manager: AppWidgetManager
    private lateinit var root: FrameLayout
    private lateinit var homeLayer: FrameLayout
    private lateinit var drawerLayer: LinearLayout
    private lateinit var appGrid: android.widget.GridLayout
    private lateinit var search: EditText
    private val pages = mutableListOf<FrameLayout>()
    private var pageIndex = 0
    private var drawerOpen = false
    private var widgetMode = false
    private var widgetTarget = "drawer"
    private var pendingWidgetId = -1
    private var pendingWidgetTarget = "home"
    private var apps = listOf<AppInfo>()
    private val dark = Color.rgb(21,22,34)
    private var homeDragMode=false
    private var homeAnimator:android.animation.ValueAnimator?=null
    private var drawerAnimator:android.animation.ValueAnimator?=null
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    data class AppInfo(val label: String, val pkg: String, val activity: String, val icon: android.graphics.drawable.Drawable, val last: Long)

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); host=AppWidgetHost(this,hostId); manager=AppWidgetManager.getInstance(this); host.startListening(); refreshApps(); build(); applyWallpaper(); checkNewApps() }
    private fun bg(c:Int, radius:Float=22f)=GradientDrawable().apply{setColor(c);cornerRadius=radius}
    private fun text(s:String,size:Float=16f,color:Int=Color.WHITE)=TextView(this).apply{text=s;textSize=size;setTextColor(color);gravity=Gravity.CENTER_VERTICAL}
    private fun button(s:String, action:()->Unit)=Button(this).apply{text=s;setOnClickListener{action()}}
    private fun build(){
        pageIndex=prefs.getInt("page_index",0).coerceAtLeast(0)
        val pageCount=prefs.getInt("page_count",1).coerceAtLeast(1)
        root=FrameLayout(this).apply{setBackgroundColor(Color.TRANSPARENT)}
        root.setOnDragListener{_,ev->when(ev.action){android.view.DragEvent.ACTION_DRAG_STARTED->ev.clipDescription?.hasMimeType("text/plain")==true;android.view.DragEvent.ACTION_DROP->{val pair=ev.clipData.getItemAt(0).text.toString().split("|",limit=2);if(pair.size==2){if(drawerOpen)showHome();addAppShortcut(pair[0],pair[1],ev.x.toInt(),ev.y.toInt())};true};else->true}}
        homeLayer=FrameLayout(this).apply{setBackgroundColor(Color.TRANSPARENT)}
        root.addView(homeLayer,FrameLayout.LayoutParams(-1,-1))
        pages.clear(); repeat(pageCount){ idx -> val pg=FrameLayout(this); pg.setBackgroundColor(Color.TRANSPARENT); homeLayer.addView(pg,FrameLayout.LayoutParams(-1,-1)); pg.visibility=if(idx==pageIndex)View.VISIBLE else View.GONE; pages.add(pg); pg.setOnLongClickListener{showHomeMenu();true}; pg.setOnTouchListener(object:View.OnTouchListener{var sx=0f;var sy=0f;override fun onTouch(v:View,e:MotionEvent):Boolean{when(e.action){MotionEvent.ACTION_DOWN->{sx=e.rawX;sy=e.rawY};MotionEvent.ACTION_UP->{val dx=sx-e.rawX;val dy=sy-e.rawY;if(kotlin.math.abs(dx)>120){changePage(if(dx>0)1 else -1);return true};if(dy>120){showDrawer(false);return true}}};return false}}) }
        homeLayer.setOnLongClickListener { showHomeMenu(); true }
        homeLayer.setOnTouchListener(object:View.OnTouchListener{
            var sy=0f; var sx=0f
            override fun onTouch(v:View,e:MotionEvent):Boolean{when(e.action){MotionEvent.ACTION_DOWN->{sy=e.rawY;sx=e.rawX};MotionEvent.ACTION_UP->{val dy=sy-e.rawY; val dx=sx-e.rawX; if(dy>100 && !drawerOpen){showDrawer(false);return true}; if(kotlin.math.abs(dx)>100){changePage(if(dx>0)1 else -1);return true}}};return false}
        })
        addSavedWidgets(activePage(),"home")
        addPinnedApps()
        addSavedShortcuts()
        addSavedFiles()
        addSavedFolders()
        val drawerButton=TextView(this).apply{text="⌃";textSize=32f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);background=bg(0x66333355);setOnClickListener{showDrawer(false)}}
        activePage().addView(drawerButton,FrameLayout.LayoutParams(64,54,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=22})
        val pageMark=text("${pageIndex+1} / ${pages.size}",12f,0xFFCDD0E0.toInt()).apply{gravity=Gravity.CENTER;setOnClickListener{changePage(1)}}
        activePage().addView(pageMark,FrameLayout.LayoutParams(70,35,Gravity.BOTTOM or Gravity.END).apply{bottomMargin=26;rightMargin=16})
        setContentView(root)
    }
    private fun addSavedWidgets(layer:FrameLayout,dest:String){
        val keys=prefs.all.keys.filter{it.startsWith("widget_dest_")}; for(k in keys){val id=k.removePrefix("widget_dest_").toIntOrNull()?:continue;if(prefs.getString(k,"")!=dest)continue;if(dest=="home"&&prefs.getInt("widget_page_$id",0)!=pageIndex)continue;if(layer.findViewWithTag<View>("host_widget_$id")!=null)continue;try{val info=manager.getAppWidgetInfo(id)?:continue;val v=host.createView(this,id,info);v.tag="host_widget_$id";v.setAppWidget(id,info);v.setOnLongClickListener{showWidgetOptions(v,id,dest);true};v.setOnTouchListener(WidgetTouch(v,id,dest));val d=resources.displayMetrics.density;val w=prefs.getInt("widget_w_$id",max(140,(info.minWidth*d).toInt()));val h=prefs.getInt("widget_h_$id",max(100,(info.minHeight*d).toInt()));v.rotation=prefs.getFloat("widget_rot_$id",0f);layer.addView(v,FrameLayout.LayoutParams(w,h).apply{leftMargin=prefs.getInt("x_${dest}_$id",24);topMargin=prefs.getInt("y_${dest}_$id",140)})}catch(_:Exception){}}
    }
    private fun addPinnedApps(){
        val keys=(0..2).map{prefs.getString("fav$it","")?:""}
        val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        for(k in keys){ if(k.isBlank()) continue; val app=apps.firstOrNull{it.pkg==k} ?: continue; row.addView(appChip(app),LinearLayout.LayoutParams(76,90)) }
        if(row.childCount>0) activePage().addView(row,FrameLayout.LayoutParams(-1,100,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=84})
    }
    private fun appChip(a:AppInfo)=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setOnClickListener{launch(a)};addView(ImageView(this@MainActivity).apply{setImageDrawable(a.icon)},LinearLayout.LayoutParams(prefs.getInt("icon_home",56),prefs.getInt("icon_home",56)));addView(text(a.label,10f).apply{gravity=Gravity.CENTER;maxLines=1})}

    private fun refreshApps(){
        val pm=packageManager; val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION") val list=pm.queryIntentActivities(intent,0)
        apps=list.mapNotNull{ri->try{val ai=ri.activityInfo; AppInfo(ri.loadLabel(pm).toString(),ai.packageName,ai.name,ri.loadIcon(pm),prefs.getLong("used_${ai.packageName}",0))}catch(_:Exception){null}}.distinctBy{it.pkg+it.activity}
        if(::appGrid.isInitialized) fillGrid(search.text.toString())
    }
    private fun launch(a:AppInfo){try{startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg,a.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));val now=System.currentTimeMillis();prefs.edit().putLong("used_${a.pkg}",now).apply();apps=apps.map{if(it.pkg==a.pkg)it.copy(last=now)else it}}catch(_:Exception){}}
    private fun showDrawer(widgets:Boolean){
        drawerOpen=true; widgetMode=widgets
        if(::drawerLayer.isInitialized)root.removeView(drawerLayer)
        drawerLayer=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(16,24,16,16);setBackgroundColor(0xEE171927.toInt())}
        val top=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        search=EditText(this).apply{hint="Buscar aplicaciones";setTextColor(Color.WHITE);setHintTextColor(0xFFAAAAAA.toInt());isSingleLine=true;setBackground(bg(0xFF292B3E.toInt(),40f));setPadding(18,4,18,4);addTextChangedListener(SimpleWatcher{fillGrid(it)})}
        top.addView(search,LinearLayout.LayoutParams(0,52,1f));top.addView(button("⚙"){startActivity(Intent(this,SettingsActivity::class.java))},LinearLayout.LayoutParams(56,52));drawerLayer.addView(top)
        val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        actions.addView(button("Apps A-Z"){widgetMode=false;fillGrid(search.text.toString())},LinearLayout.LayoutParams(0,48,1f))
        actions.addView(button("Widgets"){widgetTarget="drawer";widgetMode=true;fillWidgets(search.text.toString());addSavedWidgetsInDrawer()},LinearLayout.LayoutParams(0,48,1f))
        actions.addView(button("＋ Archivo"){pickFile()},LinearLayout.LayoutParams(0,48,1f));actions.addView(button("＋ Carpeta"){createDrawerFolder()},LinearLayout.LayoutParams(0,48,1f));drawerLayer.addView(actions)
        val scroll=ScrollView(this);appGrid=android.widget.GridLayout(this).apply{columnCount=prefs.getInt("drawer_cols",4)};scroll.addView(appGrid);drawerLayer.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        drawerLayer.setOnLongClickListener{showHomeMenu();true}; drawerLayer.setOnDragListener{_,ev->when(ev.action){android.view.DragEvent.ACTION_DRAG_STARTED->ev.clipDescription?.hasMimeType("text/plain")==true;android.view.DragEvent.ACTION_DROP->{val parts=ev.clipData.getItemAt(0).text.toString().split("|",limit=2);if(parts.size==2){showHome();addAppShortcut(parts[0],parts[1],ev.x.toInt(),ev.y.toInt())};true};else->true}}; val du=prefs.getString("wall_drawer",null); if(du!=null)try{contentResolver.openInputStream(Uri.parse(du))?.use{drawerLayer.background=android.graphics.drawable.Drawable.createFromStream(it,null)}}catch(_:Exception){}; if(prefs.getBoolean("anim_drawer",false))startAnimated(drawerLayer,"drawer"); root.addView(drawerLayer,FrameLayout.LayoutParams(-1,-1)); if(widgets){fillWidgets(); addSavedWidgetsInDrawer()} else fillGrid("")
    }
    private fun fillGrid(query:String){
        if(!::appGrid.isInitialized)return; if(widgetMode){fillWidgets(query);addSavedWidgetsInDrawer();return}; appGrid.removeAllViews()
        val mode=prefs.getString("sort","A-Z")?:"A-Z"
        val q=query.trim().lowercase()
        val sorted=when(mode){"Z-A"->apps.sortedByDescending{it.label.lowercase()};"Más usadas"->apps.sortedWith(compareByDescending<AppInfo>{it.last}.thenBy{it.label.lowercase()});"Más recientes"->apps.sortedByDescending{try{packageManager.getPackageInfo(it.pkg,0).firstInstallTime}catch(_:Exception){0L}};else->apps.sortedBy{it.label.lowercase()}}
        sorted.filter{q.isEmpty()||it.label.lowercase().contains(q)}.forEach{appGrid.addView(appCell(it))}
        addSavedDrawerFolders(q)
    }
    private fun appCell(a:AppInfo):View{
        val size=(resources.displayMetrics.widthPixels / prefs.getInt("drawer_cols",4)).coerceAtLeast(72)
        val cell=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(4,12,4,12);setOnClickListener{animateLaunch(a)};setOnLongClickListener{showAppOptions(a);true}}
        cell.addView(ImageView(this).apply{setImageDrawable(a.icon)},LinearLayout.LayoutParams(prefs.getInt("icon_drawer",48),prefs.getInt("icon_drawer",48)));cell.addView(text(a.label,11f).apply{gravity=Gravity.CENTER;maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END});cell.addView(TextView(this).apply{text="⋮";gravity=Gravity.CENTER;setTextColor(0xFFBFC5DE.toInt());setOnClickListener{showAppOptions(a)}},LinearLayout.LayoutParams(36,30)); cell.setOnLongClickListener{ val clip=android.content.ClipData.newPlainText("pkg",a.pkg+"|"+a.activity); val shadow=View.DragShadowBuilder(cell); if(android.os.Build.VERSION.SDK_INT>=24) cell.startDragAndDrop(clip,shadow,null,0) else cell.startDrag(clip,shadow,null,0); true }
        return cell.apply{layoutParams=android.widget.GridLayout.LayoutParams().apply{width=size;height=92}}
    }
    private fun animateLaunch(a:AppInfo){ val icon=ImageView(this).apply{setImageDrawable(a.icon);scaleX=.2f;scaleY=.2f;alpha=.4f};root.addView(icon,FrameLayout.LayoutParams(110,110,Gravity.CENTER));icon.animate().scaleX(5f).scaleY(5f).alpha(0f).setDuration(240).withEndAction{root.removeView(icon);launch(a)}.start() }
    private fun addSavedWidgetsInDrawer(){
        val ids=prefs.all.keys.filter{it.startsWith("widget_dest_")&&prefs.getString(it,"")=="drawer"}.mapNotNull{it.removePrefix("widget_dest_").toIntOrNull()}
        ids.forEach{id->try{val info=manager.getAppWidgetInfo(id)?:return@forEach;val v=host.createView(this,id,info);v.tag="host_widget_$id";v.setAppWidget(id,info);v.setOnLongClickListener{showWidgetOptions(v,id,"drawer");true};val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(8,8,8,8);addView(v,LinearLayout.LayoutParams(-1,max(160,(info.minHeight*resources.displayMetrics.density).toInt())))};appGrid.addView(row,android.widget.GridLayout.LayoutParams().apply{width=resources.displayMetrics.widthPixels-40;height=max(180,(info.minHeight*resources.displayMetrics.density).toInt()+16)})}catch(_:Exception){}}
    }
    private fun fillWidgets(query:String=""){
        appGrid.removeAllViews(); val providers=manager.installedProviders.sortedWith(compareBy({it.loadLabel(packageManager).toString().lowercase()},{it.provider.className})).filter{p->val app=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.provider.packageName,0)).toString()}catch(_:Exception){p.provider.packageName};(app+" "+p.loadLabel(packageManager)).contains(query,true)}
        var lastApp=""
        providers.forEachIndexed{index,p-> val item=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(12,12,12,12);setBackground(bg(0xFF292B3E.toInt(),18f));setOnClickListener{showWidgetDetail(p,widgetTarget)}}
            val label=p.loadLabel(packageManager).toString(); val app=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.provider.packageName,0)).toString()}catch(_:Exception){p.provider.packageName}
            if(app!=lastApp){appGrid.addView(text(app,15f,0xFF8C9EFF.toInt()).apply{setPadding(12,18,4,6)},android.widget.GridLayout.LayoutParams().apply{width=resources.displayMetrics.widthPixels-40;height=44});lastApp=app}
            item.addView(text("$app · Widget ${index+1}\n$label · ${p.minWidth}×${p.minHeight} dp",14f),LinearLayout.LayoutParams(0,64,1f));item.addView(button("Añadir"){showWidgetDetail(p,widgetTarget)});appGrid.addView(item,android.widget.GridLayout.LayoutParams().apply{width=resources.displayMetrics.widthPixels-40;height=90})
        }
    }
    private fun showWidgetDetail(p:AppWidgetProviderInfo, dest:String){
        val app=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.provider.packageName,0)).toString()}catch(_:Exception){p.provider.packageName};val label=p.loadLabel(packageManager).toString()
        android.app.AlertDialog.Builder(this).setTitle(app).setMessage("Widget: $label\nTamaño inicial: ${p.minWidth} × ${p.minHeight} dp\nProveedor: ${p.provider.className}").setNegativeButton("Cancelar",null).setPositiveButton("Continuar"){_,_->addWidget(p,dest)}.show()
    }
    private fun addWidget(p:AppWidgetProviderInfo,dest:String){
        val id=host.allocateAppWidgetId(); pendingWidgetId=id; pendingWidgetTarget=dest
        val bound=manager.bindAppWidgetIdIfAllowed(id,p.provider)
        if(!bound){try{startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,p.provider),710)}catch(_:Exception){host.deleteAppWidgetId(id);Toast.makeText(this,"Android no permitió añadir este widget",Toast.LENGTH_LONG).show()};return}
        configureOrAttach(id,p,dest)
    }
    private fun configureOrAttach(id:Int,p:AppWidgetProviderInfo,dest:String){
        if(p.configure!=null){try{host.startAppWidgetConfigureActivityForResult(this,id,0,712,null);return}catch(_:Exception){host.deleteAppWidgetId(id);Toast.makeText(this,"No se pudo configurar el widget",Toast.LENGTH_LONG).show();return}}
        if(dest=="home" && drawerOpen)showHome()
        attachWidget(id,p,dest)
    }
    override fun onActivityResult(req:Int,res:Int,data:Intent?){
        super.onActivityResult(req,res,data)
        if(req==710 && res==RESULT_OK){
            val widgetId=data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1) ?: -1
            val id=if(widgetId!=-1)widgetId else pendingWidgetId
            if(id!=-1){val info=manager.getAppWidgetInfo(id);if(info!=null)configureOrAttach(id,info,pendingWidgetTarget)}
        } else if(req==710 && pendingWidgetId!=-1){host.deleteAppWidgetId(pendingWidgetId);pendingWidgetId=-1}
        if(req==712){val id=data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pendingWidgetId)?:pendingWidgetId;if(id!=-1){if(res==RESULT_OK){val info=manager.getAppWidgetInfo(id);if(info!=null){if(pendingWidgetTarget=="home"&&drawerOpen)showHome();attachWidget(id,info,pendingWidgetTarget)}} else host.deleteAppWidgetId(id)};pendingWidgetId=-1}
        if(req==711 && res==RESULT_OK){val uri=data?.data;if(uri!=null)addFileShortcut(uri)}
        if(req==713 && res==RESULT_OK){
            val uri=data?.data
            if(uri!=null){try{contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){};prefs.edit().putString("wall_home",uri.toString()).apply();applyWallpaper()}
        }
    }
    private fun attachWidget(id:Int,p:AppWidgetProviderInfo,dest:String){
        val v=host.createView(this,id,p);v.setAppWidget(id,p);v.setOnLongClickListener{showWidgetOptions(v,id,dest);true};v.setOnTouchListener(WidgetTouch(v,id,dest))
        val d=resources.displayMetrics.density; val w=prefs.getInt("widget_w_$id",max(140,(p.minWidth*d).toInt()));val h=prefs.getInt("widget_h_$id",max(100,(p.minHeight*d).toInt()));v.rotation=prefs.getFloat("widget_rot_$id",0f)
        if(dest=="drawer"&&drawerOpen){val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(8,8,8,8);addView(v,LinearLayout.LayoutParams(-1,h))};appGrid.addView(row,android.widget.GridLayout.LayoutParams().apply{width=resources.displayMetrics.widthPixels-40;height=h+16})}
        else {val layer=activePage();val x=prefs.getInt("x_${dest}_$id",24);val y=prefs.getInt("y_${dest}_$id",120);layer.addView(v,FrameLayout.LayoutParams(w,h).apply{leftMargin=x;topMargin=y})}
        prefs.edit().putString("widget_dest_$id",dest).putInt("widget_page_$id",pageIndex).apply()
        if(drawerOpen&&dest=="drawer") Toast.makeText(this,"Widget añadido al cajón",Toast.LENGTH_SHORT).show()
    }
    private inner class WidgetTouch(val v:View,val id:Int,val dest:String):View.OnTouchListener{
        var sx=0f;var sy=0f;var ox=0;var oy=0;var dx=0f;var dy=0f;var oldDist=0f;var oldAngle=0f;var multi=false;var moved=false;var downAt=0L
        override fun onTouch(view:View,e:MotionEvent):Boolean{val lp=v.layoutParams as? FrameLayout.LayoutParams?:return false
            when(e.actionMasked){MotionEvent.ACTION_DOWN->{sx=e.rawX;sy=e.rawY;ox=lp.leftMargin;oy=lp.topMargin;multi=false;moved=false;downAt=e.eventTime;return false}
                MotionEvent.ACTION_POINTER_DOWN->{if(e.pointerCount>=2){multi=true;dx=e.getX(1)-e.getX(0);dy=e.getY(1)-e.getY(0);oldDist=kotlin.math.sqrt(dx*dx+dy*dy);oldAngle=Math.toDegrees(kotlin.math.atan2(dy.toDouble(),dx.toDouble())).toFloat();return true}}
                MotionEvent.ACTION_MOVE->{if(multi&&e.pointerCount>=2){dx=e.getX(1)-e.getX(0);dy=e.getY(1)-e.getY(0);val dist=kotlin.math.sqrt(dx*dx+dy*dy);if(oldDist>0){val scale=(dist/oldDist).coerceIn(.8f,1.2f);lp.width=(lp.width*scale).toInt().coerceIn(80,resources.displayMetrics.widthPixels);lp.height=(lp.height*scale).toInt().coerceIn(80,resources.displayMetrics.heightPixels);val angle=Math.toDegrees(kotlin.math.atan2(dy.toDouble(),dx.toDouble())).toFloat();v.rotation+=angle-oldAngle;oldAngle=angle;oldDist=dist;v.layoutParams=lp;prefs.edit().putInt("widget_w_$id",lp.width).putInt("widget_h_$id",lp.height).putFloat("widget_rot_$id",v.rotation).apply();manager.updateAppWidgetOptions(id,Bundle().apply{putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,(lp.width/resources.displayMetrics.density).toInt());putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,(lp.height/resources.displayMetrics.density).toInt())})};return true};if(e.pointerCount==1){if(e.eventTime-downAt<320)return false;val tx=(e.rawX-sx).toInt();val ty=(e.rawY-sy).toInt();if(kotlin.math.abs(tx)+kotlin.math.abs(ty)>10)moved=true;if(moved){lp.leftMargin=ox+tx;lp.topMargin=oy+ty;v.layoutParams=lp;return true};return false}}
                MotionEvent.ACTION_UP->{if(!multi && moved){if(dest=="home"&&e.rawX>resources.displayMetrics.widthPixels-35){val old=v.parent as? ViewGroup;old?.removeView(v);changePage(1);val nl=FrameLayout.LayoutParams(lp.width,lp.height).apply{leftMargin=20;topMargin=lp.topMargin};activePage().addView(v,nl);prefs.edit().putInt("widget_page_$id",pageIndex).putInt("x_${dest}_$id",20).putInt("y_${dest}_$id",lp.topMargin).apply()}else if(dest=="home"&&e.rawX<35&&pageIndex>0){val old=v.parent as? ViewGroup;old?.removeView(v);changePage(-1);activePage().addView(v,FrameLayout.LayoutParams(lp.width,lp.height).apply{leftMargin=resources.displayMetrics.widthPixels-lp.width-20;topMargin=lp.topMargin});prefs.edit().putInt("widget_page_$id",pageIndex).apply()}else prefs.edit().putInt("x_${dest}_$id",lp.leftMargin).putInt("y_${dest}_$id",lp.topMargin).apply();return true}}
            };return multi
        }
    }
    private fun showWidgetOptions(v:View,id:Int,dest:String){
        val menu=arrayOf("Ajustar tamaño (50%)","Ajustar tamaño (75%)","Ajustar a pantalla","Girar 90°","Mover a la pantalla siguiente","Mover a la pantalla anterior","Quitar widget","Editar widget")
        android.app.AlertDialog.Builder(this).setTitle("Widget").setItems(menu){_,which->
            when(which){
                0,1,2->{
                    val lp=v.layoutParams;val density=resources.displayMetrics.density
                    val width=when(which){0->(resources.displayMetrics.widthPixels*.5f).toInt();1->(resources.displayMetrics.widthPixels*.75f).toInt();else->resources.displayMetrics.widthPixels}
                    val height=when(which){0->(resources.displayMetrics.heightPixels*.25f).toInt();1->(resources.displayMetrics.heightPixels*.5f).toInt();else->resources.displayMetrics.heightPixels}
                    if(lp is FrameLayout.LayoutParams){lp.width=width;lp.height=height;lp.leftMargin=0;lp.topMargin=0;v.layoutParams=lp;prefs.edit().putInt("widget_w_$id",width).putInt("widget_h_$id",height).putInt("x_${dest}_$id",0).putInt("y_${dest}_$id",0).apply()}
                    else if(lp is LinearLayout.LayoutParams){lp.width=-1;lp.height=height;v.layoutParams=lp}
                    manager.updateAppWidgetOptions(id,Bundle().apply{putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,(width/density).toInt());putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,(height/density).toInt())})
                }
                3->{v.rotation=(v.rotation+90f)%360f;prefs.edit().putFloat("widget_rot_$id",v.rotation).apply()}
                4->moveWidgetPage(v,id,dest,1)
                5->moveWidgetPage(v,id,dest,-1)
                6->{(v.parent as? ViewGroup)?.removeView(v);host.deleteAppWidgetId(id);prefs.edit().remove("widget_dest_$id").remove("widget_w_$id").remove("widget_h_$id").remove("widget_page_$id").apply()}
                7->try{host.startAppWidgetConfigureActivityForResult(this,id,0,712,null)}catch(_:Exception){Toast.makeText(this,"Este widget no ofrece configuración",Toast.LENGTH_SHORT).show()}
            }
        }.show()
    }
    private fun moveWidgetPage(v:View,id:Int,dest:String,delta:Int){
        if(dest!="home"){Toast.makeText(this,"Los widgets del cajón se quedan en el cajón",Toast.LENGTH_SHORT).show();return}
        val lp=v.layoutParams as? FrameLayout.LayoutParams?:return
        val oldPage=prefs.getInt("widget_page_$id",pageIndex)
        if(delta<0&&oldPage==0)return
        if(oldPage!=pageIndex){Toast.makeText(this,"Cambia a la pantalla donde está el widget primero",Toast.LENGTH_SHORT).show();return}
        val old=v.parent as? ViewGroup;old?.removeView(v);changePage(delta)
        val x=if(delta>0)20 else resources.displayMetrics.widthPixels-lp.width-20
        activePage().addView(v,FrameLayout.LayoutParams(lp.width,lp.height).apply{leftMargin=x;topMargin=lp.topMargin})
        prefs.edit().putInt("widget_page_$id",pageIndex).putInt("x_home_$id",x).putInt("y_home_$id",lp.topMargin).apply()
    }
    private fun showHomeMenu(){android.app.AlertDialog.Builder(this).setTitle("Pantalla de inicio").setItems(arrayOf("Widgets","Crear carpeta","Añadir pantalla","Fondo de pantalla","Ajustes de la pantalla","Añadir archivo o imagen","Cajón de aplicaciones")){_,w->when(w){0->{widgetTarget="home";showDrawer(true)};1->createFolder(activePage());2->{changePage(1)};3->chooseWallpaper();4->startActivity(Intent(this,SettingsActivity::class.java));5->pickFile();6->showDrawer(false)}}.show()}
    private fun showHomeShortcutOptions(v:View,a:AppInfo){
        android.app.AlertDialog.Builder(this).setTitle(a.label).setItems(arrayOf("Abrir","Quitar de Inicio","Elegir acceso rápido","Información de la aplicación")){_,i->when(i){0->launch(a);1->{(v.parent as? ViewGroup)?.removeView(v);val key="shortcut_${a.pkg}_${a.activity.hashCode()}";val set=prefs.getStringSet("shortcuts",emptySet())?.toMutableSet()?:mutableSetOf();set.remove(key);prefs.edit().putStringSet("shortcuts",set).remove(key).apply()};2->chooseFavorite(a);3->startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${a.pkg}")))}}.show()
    }
    private fun showAppOptions(a:AppInfo){android.app.AlertDialog.Builder(this).setTitle(a.label).setItems(arrayOf("Abrir","Añadir a inicio","Elegir como acceso rápido","Crear carpeta","Información de la aplicación")){_,w->when(w){0->launch(a);1->addAppShortcut(a.pkg,a.activity,resources.displayMetrics.widthPixels/2,resources.displayMetrics.heightPixels/2);2->chooseFavorite(a);3->createFolder(activePage());4->startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${a.pkg}")))}}.show()}
    private fun createDrawerFolder(){
        val nameInput=EditText(this).apply{hint="Nombre de la carpeta"}
        android.app.AlertDialog.Builder(this).setTitle("Nueva carpeta del cajón").setView(nameInput).setNegativeButton("Cancelar",null).setPositiveButton("Continuar"){_,_->
            val list=apps.sortedBy{it.label.lowercase()};val checked=BooleanArray(list.size)
            android.app.AlertDialog.Builder(this).setTitle("Elige las aplicaciones").setMultiChoiceItems(list.map{it.label}.toTypedArray(),checked){_,which,on->checked[which]=on}.setNegativeButton("Cancelar",null).setPositiveButton("Crear carpeta"){_,_->
                val name=nameInput.text.toString().ifBlank{"Carpeta"};val set=list.filterIndexed{idx,_->checked[idx]}.map{it.pkg+"|"+it.activity}.toSet();val key="folder_${System.currentTimeMillis()}"
                prefs.edit().putString("${key}_name",name).putStringSet("${key}_apps",set).putString("${key}_dest","drawer").putInt("${key}_page",0).apply();addSavedDrawerFolders("")
            }.show()
        }.show()
    }
    private fun addSavedDrawerFolders(query:String){
        prefs.all.keys.filter{it.startsWith("folder_")&&it.endsWith("_name")}.forEach{keyName->val key=keyName.removeSuffix("_name");if(prefs.getString("${key}_dest","home")!="drawer")return@forEach;val name=prefs.getString(keyName,"Carpeta")?:"Carpeta";if(query.isNotBlank()&&!name.contains(query,true))return@forEach
            if(appGrid.findViewWithTag<View>(key)!=null)return@forEach
            val row=LinearLayout(this).apply{tag=key;orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(6,10,6,10);setOnClickListener{openFolder(key)};setOnLongClickListener{android.app.AlertDialog.Builder(this@MainActivity).setTitle(name).setItems(arrayOf("Cambiar nombre","Eliminar carpeta")){_,i->if(i==0){val e=EditText(this@MainActivity).apply{setText(name)};android.app.AlertDialog.Builder(this@MainActivity).setTitle("Cambiar nombre").setView(e).setPositiveButton("Guardar"){_,_->prefs.edit().putString(keyName,e.text.toString()).apply();if(widgetMode)fillGrid(search.text.toString())}.show()}else{prefs.edit().remove(keyName).remove("${key}_apps").remove("${key}_dest").apply();appGrid.removeView(this)}}.show();true};addView(TextView(this@MainActivity).apply{text="📁";textSize=34f;gravity=Gravity.CENTER});addView(text(name,11f).apply{gravity=Gravity.CENTER;maxLines=1})}
            appGrid.addView(row,android.widget.GridLayout.LayoutParams().apply{width=(resources.displayMetrics.widthPixels/prefs.getInt("drawer_cols",4)).coerceAtLeast(80);height=94})
        }
    }
    private fun createFolder(target:FrameLayout){
        val input=EditText(this).apply{hint="Nombre de la carpeta"}
        android.app.AlertDialog.Builder(this).setTitle("Nueva carpeta").setView(input).setNegativeButton("Cancelar",null).setPositiveButton("Continuar"){_,_->
            val name=input.text.toString().ifBlank{"Carpeta"}; val list=apps.sortedBy{it.label.lowercase()}; val checked=BooleanArray(list.size)
            android.app.AlertDialog.Builder(this).setTitle("Elige las aplicaciones").setMultiChoiceItems(list.map{it.label}.toTypedArray(),checked){_,which,on->checked[which]=on}.setNegativeButton("Cancelar",null).setPositiveButton("Guardar carpeta"){_,_->
                val pkgs=list.filterIndexed{idx,_->checked[idx]}.map{it.pkg+"|"+it.activity}.toSet();val key="folder_${System.currentTimeMillis()}"
                prefs.edit().putString("${key}_name",name).putStringSet("${key}_apps",pkgs).putString("${key}_dest","home").putInt("${key}_page",pageIndex).putInt("${key}_x",80).putInt("${key}_y",180).apply(); addFolderView(target,key)
            }.show()
        }.show()
    }
    private fun addFolderView(target:FrameLayout,key:String){
        if(target.findViewWithTag<View>(key)!=null)return
        val name=prefs.getString("${key}_name","Carpeta")?:"Carpeta"
        val f=LinearLayout(this).apply{tag=key;orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(8,8,8,8);background=bg(0x55333355);addView(TextView(this@MainActivity).apply{text="📁";textSize=34f;gravity=Gravity.CENTER});addView(text(name,12f).apply{gravity=Gravity.CENTER});setOnClickListener{openFolder(key)};setOnLongClickListener{android.app.AlertDialog.Builder(this@MainActivity).setTitle(name).setItems(arrayOf("Cambiar nombre","Eliminar carpeta")){_,i->if(i==1){target.removeView(this);prefs.edit().remove("${key}_name").remove("${key}_apps").remove("${key}_page").remove("${key}_x").remove("${key}_y").apply()}else{val e=EditText(this@MainActivity).apply{setText(name)};android.app.AlertDialog.Builder(this@MainActivity).setTitle("Cambiar nombre").setView(e).setPositiveButton("Guardar"){_,_->prefs.edit().putString("${key}_name",e.text.toString()).apply();(getChildAt(1) as TextView).text=e.text.toString()}.show()}}.show();true}}
        target.addView(f,FrameLayout.LayoutParams(90,90).apply{leftMargin=prefs.getInt("${key}_x",80);topMargin=prefs.getInt("${key}_y",180)})
        f.setOnTouchListener(object:View.OnTouchListener{var sx=0f;var sy=0f;var ox=0;var oy=0;var moved=false;override fun onTouch(v:View,e:MotionEvent):Boolean{val lp=v.layoutParams as? FrameLayout.LayoutParams?:return false;when(e.action){MotionEvent.ACTION_DOWN->{sx=e.rawX;sy=e.rawY;ox=lp.leftMargin;oy=lp.topMargin;moved=false;return false};MotionEvent.ACTION_MOVE->{val dx=(e.rawX-sx).toInt();val dy=(e.rawY-sy).toInt();if(kotlin.math.abs(dx)+kotlin.math.abs(dy)>10)moved=true;if(moved){lp.leftMargin=ox+dx;lp.topMargin=oy+dy;v.layoutParams=lp};return moved};MotionEvent.ACTION_UP->{if(moved){prefs.edit().putInt("${key}_x",lp.leftMargin).putInt("${key}_y",lp.topMargin).apply();return true}}};return false}})
    }
    private fun openFolder(key:String){val comps=prefs.getStringSet("${key}_apps",emptySet())?:emptySet();val list=comps.mapNotNull{val q=it.split("|",limit=2);apps.firstOrNull{a->q.size==2&&a.pkg==q[0]&&a.activity==q[1]}};android.app.AlertDialog.Builder(this).setTitle(prefs.getString("${key}_name","Carpeta")).setItems(list.map{it.label}.toTypedArray()){_,i->launch(list[i])}.setPositiveButton("Listo",null).show()}
    private fun addSavedFolders(){prefs.all.keys.filter{it.startsWith("folder_")&&it.endsWith("_name")}.forEach{val key=it.removeSuffix("_name");if(prefs.getString("${key}_dest","home")=="home"&&prefs.getInt("${key}_page",0)==pageIndex)addFolderView(activePage(),key)}}
    private fun addSavedShortcuts(){prefs.getStringSet("shortcuts",emptySet())?.forEach{key->val bits=prefs.getString(key,null)?.split("|",limit=5)?:return@forEach;if(bits.size<4)return@forEach;val pkg=bits[0];val cls=bits[1];val x=bits[2].toIntOrNull()?:100;val y=bits[3].toIntOrNull()?:150;val pg=bits.getOrNull(4)?.toIntOrNull()?:0;if(pg==pageIndex)addAppShortcut(pkg,cls,x,y,false)}}
    private fun saveShortcutPosition(pkg:String,cls:String,x:Int,y:Int,page:Int){val key="shortcut_${pkg}_${cls.hashCode()}";val set=prefs.getStringSet("shortcuts",emptySet())?.toMutableSet()?:mutableSetOf();set.add(key);prefs.edit().putStringSet("shortcuts",set).putString(key,"$pkg|$cls|$x|$y|$page").apply()}
    private fun chooseFavorite(a:AppInfo){android.app.AlertDialog.Builder(this).setTitle("Asignar acceso rápido").setItems(arrayOf("Acceso 1","Acceso 2","Acceso 3")){_,i->prefs.edit().putString("fav$i",a.pkg).apply();Toast.makeText(this,"${a.label} asignada al acceso ${i+1}",Toast.LENGTH_SHORT).show();build()}.show()}
    private fun showHome(){drawerOpen=false;root.removeView(drawerLayer)}
    private fun pickFile(){try{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),711)}catch(_:Exception){}}
    private fun addFileShortcut(uri:Uri){
        val name=contentResolver.query(uri,null,null,null,null)?.use{if(it.moveToFirst()){val i=it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(i>=0)it.getString(i)else "Archivo"}else "Archivo"}?:"Archivo"
        try{contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
        val key="file_${uri.toString().hashCode()}"
        prefs.edit().putString("${key}_uri",uri.toString()).putString("${key}_name",name).putInt("${key}_page",pageIndex).putInt("${key}_x",40).putInt("${key}_y",200).apply()
        addFileView(activePage(),key)
    }
    private fun addSavedFiles(){prefs.all.keys.filter{it.startsWith("file_")&&it.endsWith("_uri")}.forEach{val key=it.removeSuffix("_uri");if(prefs.getInt("${key}_page",0)==pageIndex)addFileView(activePage(),key)}}
    private fun addFileView(target:FrameLayout,key:String){
        if(target.findViewWithTag<View>(key)!=null)return
        val uri=prefs.getString("${key}_uri",null)?:return;val name=prefs.getString("${key}_name","Archivo")?:"Archivo"
        val view=TextView(this).apply{tag=key;text="📄\n$name";gravity=Gravity.CENTER;setTextColor(Color.WHITE);setBackground(bg(0x55333355));setOnClickListener{try{startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri),contentResolver.getType(Uri.parse(uri))?:"*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}catch(_:Exception){Toast.makeText(this@MainActivity,"No hay una app compatible para abrirlo",Toast.LENGTH_SHORT).show()}};setOnLongClickListener{android.app.AlertDialog.Builder(this@MainActivity).setTitle(name).setItems(arrayOf("Quitar de inicio","Cancelar")){_,i->if(i==0){target.removeView(this);prefs.edit().remove("${key}_uri").remove("${key}_name").remove("${key}_page").remove("${key}_x").remove("${key}_y").apply()}}.show();true}}
        target.addView(view,FrameLayout.LayoutParams(120,100,Gravity.TOP or Gravity.LEFT).apply{leftMargin=prefs.getInt("${key}_x",40);topMargin=prefs.getInt("${key}_y",200)})
    }
    private fun chooseWallpaper(){val i=Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");startActivityForResult(i,713)}
    private fun cycleWallpaper(){ }
    private fun applyWallpaper(){
        val uri=prefs.getString("wall_home",null)
        if(uri!=null){try { val d=contentResolver.openInputStream(Uri.parse(uri))?.use{android.graphics.drawable.Drawable.createFromStream(it,null)}; if(d!=null){homeAnimator?.cancel();homeLayer.background=d}; return } catch(_:Exception){}}
        if(prefs.getBoolean("anim_home",false))startAnimated(homeLayer,"home") else {homeAnimator?.cancel();homeLayer.setBackgroundColor(Color.TRANSPARENT)}
    }
    private fun startAnimated(view:View,key:String){
        val colors=when(prefs.getString("anim_style_$key","Aurora")){"Fuego"->intArrayOf(0xFF35120B.toInt(),0xFFE05A20.toInt(),0xFF401000.toInt());"Océano"->intArrayOf(0xFF061A36.toInt(),0xFF167B90.toInt(),0xFF111B49.toInt());else->intArrayOf(0xFF17123A.toInt(),0xFF135A70.toInt(),0xFF42245E.toInt())}
        val anim=android.animation.ValueAnimator.ofFloat(0f,1f).apply{duration=8000;repeatCount=android.animation.ValueAnimator.INFINITE;repeatMode=android.animation.ValueAnimator.REVERSE;addUpdateListener{val f=it.animatedValue as Float;val c1=android.animation.ArgbEvaluator().evaluate(f,colors[0],colors[1]) as Int;val c2=android.animation.ArgbEvaluator().evaluate(f,colors[2],colors[0]) as Int;view.background=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,intArrayOf(c1,c2))};start()}
        if(key=="home"){homeAnimator?.cancel();homeAnimator=anim}else{drawerAnimator?.cancel();drawerAnimator=anim}
    }
    private fun activePage():FrameLayout = pages.getOrNull(pageIndex) ?: homeLayer
    private fun changePage(delta:Int){
        if(pages.isEmpty())return
        var next=pageIndex+delta
        if(next>=pages.size){val pg=FrameLayout(this);homeLayer.addView(pg,FrameLayout.LayoutParams(-1,-1));pages.add(pg);prefs.edit().putInt("page_count",pages.size).apply()}
        if(next<0)return
        pages.getOrNull(pageIndex)?.visibility=View.GONE;pageIndex=next;pages.getOrNull(pageIndex)?.visibility=View.VISIBLE
        prefs.edit().putInt("page_index",pageIndex).apply();addSavedWidgets(activePage(),"home");addSavedFolders();addSavedShortcuts();addSavedFiles()
    }
    private fun addAppShortcut(pkg:String,cls:String,x:Int,y:Int,persist:Boolean=true){
        val shortcutKey="shortcut_${pkg}_${cls.hashCode()}"; if(activePage().findViewWithTag<View>(shortcutKey)!=null)return
        if(persist&&x>resources.displayMetrics.widthPixels-40){changePage(1)} else if(persist&&x<40&&pageIndex>0){changePage(-1)}
        val ri=apps.firstOrNull{it.pkg==pkg&&it.activity==cls}?:return
        val v=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;addView(ImageView(this@MainActivity).apply{setImageDrawable(ri.icon)},LinearLayout.LayoutParams(prefs.getInt("icon_home",56),prefs.getInt("icon_home",56)));addView(text(ri.label,11f).apply{gravity=Gravity.CENTER;maxLines=1})}
        v.tag=shortcutKey
        val iconSize=prefs.getInt("icon_home",56);val slotWidth=(resources.displayMetrics.widthPixels/prefs.getInt("home_cols",4)).coerceAtLeast(72);val params=FrameLayout.LayoutParams(slotWidth,iconSize+36).apply{leftMargin=(x-slotWidth/2).coerceAtLeast(0);topMargin=(y-iconSize/2).coerceAtLeast(0)}
        activePage().addView(v,params)
        val handler=android.os.Handler(android.os.Looper.getMainLooper());var sx=0f;var sy=0f;var ox=params.leftMargin;var oy=params.topMargin;var moved=false;var longPressed=false;var longTask:Runnable?=null
        v.setOnTouchListener{view,event->when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{sx=event.rawX;sy=event.rawY;val lp=view.layoutParams as FrameLayout.LayoutParams;ox=lp.leftMargin;oy=lp.topMargin;moved=false;longPressed=false;longTask=Runnable{longPressed=true;showHomeShortcutOptions(view,ri)};handler.postDelayed(longTask!!,550);true}
            MotionEvent.ACTION_MOVE->{val ddx=(event.rawX-sx).toInt();val ddy=(event.rawY-sy).toInt();if(kotlin.math.abs(ddx)+kotlin.math.abs(ddy)>12){handler.removeCallbacks(longTask!!);moved=true;val lp=view.layoutParams as FrameLayout.LayoutParams;lp.leftMargin=ox+ddx;lp.topMargin=oy+ddy;view.layoutParams=lp};true}
            MotionEvent.ACTION_UP->{handler.removeCallbacks(longTask!!);if(moved){val lp=view.layoutParams as FrameLayout.LayoutParams;var nx=lp.leftMargin;var ny=lp.topMargin;if(event.rawX>resources.displayMetrics.widthPixels-36){val old=view.parent as? ViewGroup;old?.removeView(view);changePage(1);nx=20;ny=lp.topMargin;activePage().addView(view,FrameLayout.LayoutParams(lp.width,lp.height).apply{leftMargin=nx;topMargin=ny})}else if(event.rawX<36&&pageIndex>0){val old=view.parent as? ViewGroup;old?.removeView(view);changePage(-1);nx=resources.displayMetrics.widthPixels-lp.width-20;ny=lp.topMargin;activePage().addView(view,FrameLayout.LayoutParams(lp.width,lp.height).apply{leftMargin=nx;topMargin=ny})};saveShortcutPosition(pkg,cls,nx+40,ny+50,pageIndex)}else if(!longPressed)launch(ri);true}
            MotionEvent.ACTION_CANCEL->{handler.removeCallbacks(longTask!!);true};else->true}}
        if(persist){saveShortcutPosition(pkg,cls,x,y,pageIndex)}
    }
    private fun checkNewApps(){
        val current=apps.map{it.pkg}.distinct().toSet();val old=prefs.getStringSet("known_apps",null)
        if(old==null){prefs.edit().putStringSet("known_apps",current).apply();return}
        val pending=prefs.getStringSet("pending_new_apps",emptySet())?.toSet()?:emptySet()
        val added=(current-old)+pending
        if(prefs.getBoolean("auto_add_new",false)&&added.isNotEmpty()){
            added.forEach{pkg-> val a=apps.firstOrNull{it.pkg==pkg}?:return@forEach; if(prefs.getStringSet("shortcuts",emptySet())?.any{prefs.getString(it,"")?.startsWith("$pkg|")==true}!=true)addAppShortcut(a.pkg,a.activity,resources.displayMetrics.widthPixels/2,resources.displayMetrics.heightPixels/2) }
            Toast.makeText(this,"${added.size} aplicación(es) nueva(s) añadida(s) a Inicio",Toast.LENGTH_LONG).show()
        }
        prefs.edit().putStringSet("known_apps",current).remove("pending_new_apps").apply()
    }
    override fun onResume(){super.onResume();refreshApps();checkNewApps();applyWallpaper()}
    override fun onPause(){super.onPause();homeAnimator?.pause();drawerAnimator?.pause()}
    override fun onDestroy(){homeAnimator?.cancel();drawerAnimator?.cancel();super.onDestroy();try{host.stopListening()}catch(_:Exception){}}
}

private class SimpleWatcher(val changed:(String)->Unit):android.text.TextWatcher{
 override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
 override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){changed(s?.toString()?:"")}
 override fun afterTextChanged(s:android.text.Editable?){}
}
