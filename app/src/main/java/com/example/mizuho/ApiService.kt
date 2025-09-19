package com.example.mizuho

import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST

interface ApiService {

        @Headers("Content-Type: application/json", "Accept: */*")
        @POST("extract_binid")
        fun extractBinId(
                @Header("Authorization") authToken: String,
                @Body request: BinIdRequest): Call<ResponseBody>

        @Headers("Content-Type: application/json", "Accept: */*")
        @POST("extract_itemid")
        fun extractItemid(
                @Header("Authorization") authToken: String,
                @Body request: BinItemRequest): Call<ResponseBody>


}