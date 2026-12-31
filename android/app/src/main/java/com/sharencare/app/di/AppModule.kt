package com.sharencare.app.di

import android.content.Context
import androidx.room.Room
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.sharencare.app.BuildConfig
import com.sharencare.app.data.local.ShareNCareDatabase
import com.sharencare.app.data.local.dao.AppPrivacyDao
import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.data.local.dao.TrustedContactDao
import com.sharencare.app.data.remote.api.ShareNCareApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder()
        .serializeNulls()
        .create()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG)
                HttpLoggingInterceptor.Level.BODY
            else
                HttpLoggingInterceptor.Level.NONE
        }
        return OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.BACKEND_URL + "/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

    @Provides
    @Singleton
    fun provideApiService(retrofit: Retrofit): ShareNCareApiService =
        retrofit.create(ShareNCareApiService::class.java)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ShareNCareDatabase =
        Room.databaseBuilder(context, ShareNCareDatabase::class.java, "sharencare.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideSessionHistoryDao(db: ShareNCareDatabase): SessionHistoryDao =
        db.sessionHistoryDao()

    @Provides
    fun provideTrustedContactDao(db: ShareNCareDatabase): TrustedContactDao =
        db.trustedContactDao()

    @Provides
    fun provideAppPrivacyDao(db: ShareNCareDatabase): AppPrivacyDao =
        db.appPrivacyDao()
}
