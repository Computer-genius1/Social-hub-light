package com.socialhub.light

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class SlideAdapter(
    private val slides: List<Slide>,
    private val onPicture: (picture: Int, description: Int) -> Unit,
    private val onGet: () -> Unit,
) : RecyclerView.Adapter<SlideAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    private companion object {
        const val WELCOME = 0
        const val SHOT = 1
        const val WORTH = 2
        const val GET = 3
    }

    override fun getItemCount() = slides.size

    override fun getItemViewType(position: Int) = when (slides[position]) {
        is Slide.Welcome -> WELCOME
        is Slide.Shot -> SHOT
        is Slide.Worth -> WORTH
        is Slide.Get -> GET
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val inflater = LayoutInflater.from(parent.context)
        if (viewType == SHOT) return Holder(inflater.inflate(R.layout.slide_shot, parent, false))

        val page = inflater.inflate(R.layout.slide_page, parent, false)
        val column = page.findViewById<ViewGroup>(R.id.column)
        when (viewType) {
            WELCOME -> inflater.inflate(R.layout.part_welcome, column, true)
            WORTH -> {
                inflater.inflate(R.layout.part_worth, column, true)
                listOf(
                    R.string.worth_1_before to R.string.worth_1_after,
                    R.string.worth_2_before to R.string.worth_2_after,
                    R.string.worth_3_before to R.string.worth_3_after,
                    R.string.worth_4_before to R.string.worth_4_after,
                ).forEach { (before, after) ->
                    val row = inflater.inflate(R.layout.row_worth, column, false)
                    row.findViewById<TextView>(R.id.before).setText(before)
                    row.findViewById<TextView>(R.id.after).setText(after)
                    column.addView(row)
                }
            }
            GET -> {
                inflater.inflate(R.layout.part_get, column, true)
                val included = column.findViewById<ViewGroup>(R.id.included)
                listOf(R.string.get_1, R.string.get_2, R.string.get_3, R.string.get_4).forEach {
                    val row = inflater.inflate(R.layout.row_included, included, false) as TextView
                    row.setText(it)
                    included.addView(row)
                }
                column.findViewById<View>(R.id.btn_get).apply {
                    markAsButton()
                    setOnClickListener { onGet() }
                }
            }
        }
        return Holder(page)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val view = holder.itemView
        // Pages are reused, so start each one at the top.
        view.findViewById<View>(R.id.scroll).scrollTo(0, 0)
        val slide = slides[position] as? Slide.Shot ?: return
        view.findViewById<TextView>(R.id.title).setText(slide.title)
        view.findViewById<TextView>(R.id.body).setText(slide.body)
        view.findViewById<PhoneStage>(R.id.stage).apply {
            contentDescription = context.getString(slide.description)
            setPictures(slide.front, slide.back, slide.show)
            onPictureTap = { onPicture(it, slide.description) }
        }
    }
}
