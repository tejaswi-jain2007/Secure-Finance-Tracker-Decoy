package com.tracker.decoy

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*

object SupabaseAuth {
    private const val SUPABASE_URL = "https://rkbnxrwprjfwtbokvxez.supabase.co"
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJrYm54cndwcmpmd3Rib2t2eGV6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzY1Mzc1NjIsImV4cCI6MjA5MjExMzU2Mn0.2pOOXg8PCaJ6uWN4kJ_ZZAN6IJ0kqO27-eZfI2ILJRg"

    val client: SupabaseClient by lazy {
        createSupabaseClient(
            supabaseUrl = SUPABASE_URL,
            supabaseKey = SUPABASE_ANON_KEY
        ) {
            install(Auth)
        }
    }

    val auth: Auth
        get() = client.auth
}
