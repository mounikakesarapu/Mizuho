package com.example.mizuho

import com.google.gson.annotations.SerializedName

data class BinItemRequest (
    @SerializedName("barcode") val barcode: String,
    @SerializedName("bin_id") val binId: String,
    @SerializedName("image") val image: String
)