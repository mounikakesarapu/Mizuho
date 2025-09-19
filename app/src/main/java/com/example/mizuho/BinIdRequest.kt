package com.example.mizuho

import com.google.gson.annotations.SerializedName

data class BinIdRequest(
    @SerializedName("bin_id")
    val binId: String,

    @SerializedName("image")
    val image: String
)
