package com.example.mizuho
import retrofit2.Call
import retrofit2.http.GET

data class GraphUser(
    val id: String,
    val displayName: String?,
    val mail: String?
)
interface Retrofit {
    @GET("v1.0/users")
    fun getMe(): Call<GraphUser>
}








