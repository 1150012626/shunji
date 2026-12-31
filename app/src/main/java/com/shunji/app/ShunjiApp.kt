package com.shunji.app

import android.app.Application
import android.content.Context
import com.shunji.app.data.NoteStore

class ShunjiApp : Application() {
    lateinit var store: NoteStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = NoteStore(this)
    }
}

val Context.noteStore: NoteStore
    get() = (applicationContext as ShunjiApp).store
