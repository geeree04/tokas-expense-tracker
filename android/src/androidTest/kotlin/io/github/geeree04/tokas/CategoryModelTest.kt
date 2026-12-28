package io.github.geeree04.tokas

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.model.TrainedCategoryModel
import java.util.Optional
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The model is a file inside the app. Its numbers are compared on the computer. */
@RunWith(AndroidJUnit4::class)
class CategoryModelTest {

    @Test
    fun itAnswersOnAPhoneToo() {
        val model = TrainedCategoryModel.load()
        assertEquals(Optional.of(Category.FOOD), model.guess("SUNRISE BAKERY"))
        assertEquals(Optional.of(Category.TRANSPORT), model.guess("bus tikets"))
        assertEquals(Optional.empty<Category>(), model.guess("Ana Example"))
    }
}
