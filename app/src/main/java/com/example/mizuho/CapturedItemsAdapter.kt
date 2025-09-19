package com.example.mizuho

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView

class CapturedItemsAdapter(private val items: List<CapturedItem>) :
    RecyclerView.Adapter<CapturedItemsAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imageView: ImageView = view.findViewById(R.id.image_barcode)
        val statusIcon: ImageView = view.findViewById(R.id.image_status)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_captured_barcode, parent, false)
        return ViewHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.imageView.setImageURI(item.imageUri)
        holder.statusIcon.setImageResource(
            if (item.isSuccess) R.drawable.baseline_check_circle_outline_24
            else R.drawable.baseline_cancel_24
        )
    }

}
