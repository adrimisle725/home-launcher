package com.adri.homelauncher

import android.app.Activity
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*

class SettingsActivity : Activity() {
    private val p by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private var pending = "home"
    private val sorts = listOf("A-Z", "Z-A", "Más usadas", "Más recientes")
    private fun label(s:String,size:Float=16f)=TextView(this).apply{text=s;textSize=size;setTextColor(Color.WHITE);setPadding(0,12,0,8)}
    private fun button(s:String,f:()->Unit)=Button(this).apply{text=s;setOnClickListener{f()}}
    private fun spinner(title:String,values:List<String>,key:String,default:Int){
        val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        row.addView(label(title))
        val sp=Spinner(this);sp.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,values)
        val saved=p.getInt(key,default).toString();sp.setSelection(values.indexOf(saved).coerceAtLeast(0))
        sp.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(a:AdapterView<*>?,v:View?,position:Int,id:Long){p.edit().putInt(key,values[position].toInt()).apply()}
            override fun onNothingSelected(a:AdapterView<*>?){}
        }
        row.addView(sp); container.addView(row)
    }
    private lateinit var container:LinearLayout
    override fun onCreate(saved:Bundle?){super.onCreate(saved);build()}
    private fun build(){
        container=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,30,24,30);setBackgroundColor(0xFF151622.toInt())}
        container.addView(label("Ajustes de Home Launcher",25f))
        container.addView(label("Inicio",19f))
        spinner("Columnas de iconos en Inicio",(2..8).map{it.toString()},"home_cols",4)
        container.addView(label("Tamaño de iconos en Inicio"))
        val sz=SeekBar(this).apply{max=48;progress=(p.getInt("icon_home",56)-32).coerceIn(0,48);setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onProgressChanged(s:SeekBar?,v:Int,u:Boolean){p.edit().putInt("icon_home",32+v).apply()};override fun onStartTrackingTouch(s:SeekBar?){};override fun onStopTrackingTouch(s:SeekBar?){}})};container.addView(sz)
        container.addView(button("＋ Crear una pantalla de Inicio"){p.edit().putInt("page_count",p.getInt("page_count",1)+1).apply();Toast.makeText(this,"Pantalla añadida. Vuelve a Inicio y desliza",Toast.LENGTH_LONG).show()})
        container.addView(button("Eliminar última pantalla vacía"){val n=p.getInt("page_count",1);if(n>1)p.edit().putInt("page_count",n-1).putInt("page_index",(n-2).coerceAtLeast(0)).apply();Toast.makeText(this,"Se actualizó el número de pantallas. No se borran accesos existentes.",Toast.LENGTH_LONG).show()})
        container.addView(label("Cajón de aplicaciones",19f))
        val sort=Spinner(this);sort.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,sorts);sort.setSelection(sorts.indexOf(p.getString("sort","A-Z")).coerceAtLeast(0));sort.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{override fun onItemSelected(a:AdapterView<*>?,v:View?,i:Int,id:Long){p.edit().putString("sort",sorts[i]).apply()};override fun onNothingSelected(a:AdapterView<*>?) {}};container.addView(label("Orden de aplicaciones"));container.addView(sort)
        spinner("Columnas de iconos en el cajón",(3..8).map{it.toString()},"drawer_cols",4)
        container.addView(label("Tamaño de iconos en el cajón"))
        val dz=SeekBar(this).apply{max=48;progress=(p.getInt("icon_drawer",48)-32).coerceIn(0,48);setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onProgressChanged(s:SeekBar?,v:Int,u:Boolean){p.edit().putInt("icon_drawer",32+v).apply()};override fun onStartTrackingTouch(s:SeekBar?){};override fun onStopTrackingTouch(s:SeekBar?){}})};container.addView(dz)
        val auto=Switch(this).apply{text="Añadir automáticamente apps nuevas a Inicio";setTextColor(Color.WHITE);isChecked=p.getBoolean("auto_add_new",false);setOnCheckedChangeListener{_,v->p.edit().putBoolean("auto_add_new",v).apply()}};container.addView(auto)
        container.addView(label("Accesos rápidos (3 aplicaciones)",19f))
        for(i in 0..2){val old=p.getString("fav$i",null);container.addView(button("${i+1}. Elegir aplicación${old?.let{" · $it"}?:""}"){chooseApp(i)})}
        container.addView(label("Fondos de pantalla",19f))
        container.addView(button("Fondo normal · Inicio"){chooseImage("home")})
        container.addView(button("Fondo normal · Cajón"){chooseImage("drawer")})
        container.addView(button("Fondo animado · Inicio (Aurora)"){setAnimated("home","Aurora")})
        container.addView(button("Fondo animado · Inicio (Océano)"){setAnimated("home","Océano")})
        container.addView(button("Fondo animado · Inicio (Fuego)"){setAnimated("home","Fuego")})
        container.addView(button("Fondo animado · Cajón (Aurora)"){setAnimated("drawer","Aurora")})
        container.addView(button("Fondo animado · Cajón (Océano)"){setAnimated("drawer","Océano")})
        container.addView(button("Fondo animado · Cajón (Fuego)"){setAnimated("drawer","Fuego")})
        container.addView(button("Quitar animación y volver al fondo del sistema"){p.edit().putBoolean("anim_home",false).putBoolean("anim_drawer",false).remove("wall_home").remove("wall_drawer").apply();Toast.makeText(this,"Se mostrará el fondo de Android",Toast.LENGTH_LONG).show()})
        container.addView(button("Fondo normal · Pantalla de bloqueo"){chooseImage("lock")})
        container.addView(button("Aplicar fondo a varias pantallas"){chooseWallpaperTargets()})
        container.addView(button("Elegir fondo animado del sistema"){try{startActivity(Intent(Intent.ACTION_SET_WALLPAPER))}catch(_:Exception){Toast.makeText(this,"Abre los fondos de pantalla desde Ajustes de Android",Toast.LENGTH_LONG).show()}})
        container.addView(label("El fondo del cajón se muestra dentro del launcher. Para Inicio/Bloqueo Android puede usar su selector oficial. Los fondos animados y las opciones disponibles dependen del fabricante.",13f))
        container.addView(label("Establecer Home Launcher como launcher predeterminado",19f))
        container.addView(button("Elegir Home Launcher como aplicación de inicio"){try{startActivity(Intent(Settings.ACTION_HOME_SETTINGS))}catch(_:Exception){try{startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))}catch(_:Exception){Toast.makeText(this,"Busca Aplicaciones predeterminadas → Aplicación de inicio en Ajustes",Toast.LENGTH_LONG).show()}}})
        setContentView(ScrollView(this).apply{addView(container)})
    }
    private fun chooseWallpaperTargets(){
        val opts=arrayOf("Inicio", "Cajón", "Bloqueo", "Inicio y cajón", "Inicio y bloqueo", "Cajón y bloqueo", "Todas")
        android.app.AlertDialog.Builder(this).setTitle("¿Dónde quieres cambiar el fondo?").setItems(opts){_,i->
            val targets=when(i){0->listOf("home");1->listOf("drawer");2->listOf("lock");3->listOf("home","drawer");4->listOf("home","lock");5->listOf("drawer","lock");else->listOf("home","drawer","lock")}
            chooseImagesFor(targets)
        }.show()
    }
    private fun chooseImagesFor(targets:List<String>){
        if(targets.size==1){chooseImage(targets[0]);return}
        android.app.AlertDialog.Builder(this).setTitle("Elige una imagen").setMessage("Se usará la misma imagen en: ${targets.joinToString()}").setNegativeButton("Cancelar",null).setPositiveButton("Elegir"){_,_->pending=targets.joinToString(",");startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),5)}.show()
    }
    private fun setAnimated(target:String,style:String){p.edit().putBoolean("anim_$target",true).putString("anim_style_$target",style).remove("wall_$target").apply();Toast.makeText(this,"Fondo animado aplicado a ${if(target=="home")"Inicio" else "el cajón"}",Toast.LENGTH_LONG).show()}
    private fun chooseImage(target:String){p.edit().putBoolean("anim_$target",false).apply();pending=target;startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),5)}
    private fun chooseApp(slot:Int){
        @Suppress("DEPRECATION") val list=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).sortedBy{it.loadLabel(packageManager).toString().lowercase()}
        val names=list.map{it.loadLabel(packageManager).toString()}.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Elige la aplicación").setItems(names){_,which->val pkg=list[which].activityInfo.packageName;p.edit().putString("fav$slot",pkg).apply();Toast.makeText(this,"Acceso ${slot+1} actualizado",Toast.LENGTH_SHORT).show();build()}.show()
    }
    override fun onActivityResult(req:Int,res:Int,data:Intent?){super.onActivityResult(req,res,data);if(req!=5||res!=RESULT_OK)return;val u=data?.data?:return;try{contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
        pending.split(",").forEach{target->when(target){"home","drawer"->{p.edit().putString("wall_$target",u.toString()).putBoolean("anim_$target",false).apply();Toast.makeText(this,"Fondo guardado para ${if(target=="home")"Inicio" else "el cajón"}",Toast.LENGTH_SHORT).show()};"lock"->{try{contentResolver.openInputStream(u)?.use{WallpaperManager.getInstance(this).setStream(it,null,true,WallpaperManager.FLAG_LOCK)};Toast.makeText(this,"Fondo de bloqueo aplicado",Toast.LENGTH_SHORT).show()}catch(e:Exception){Toast.makeText(this,"Android no permitió cambiar el fondo de bloqueo",Toast.LENGTH_LONG).show()}}}}
    }
}
