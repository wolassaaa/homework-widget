package app.homeworkwidget

import app.homeworkwidget.core.Strings
import androidx.compose.runtime.Composable
import androidx.glance.LocalContext
import app.homeworkwidget.core.WidgetModel
import app.homeworkwidget.widget.ListWidgetContent
import app.homeworkwidget.widget.NextDueContent

/** Set by each test before the Glance preview adapter calls one of the functions below by name. */
object PreviewModel {
    var current: WidgetModel = WidgetModel.Loading
    var strings: Strings = Strings.CHINESE
}

@Composable fun ListWidgetPreview() = ListWidgetContent(LocalContext.current, PreviewModel.current, PreviewModel.strings)
@Composable fun NextDuePreview() = NextDueContent(LocalContext.current, PreviewModel.current, PreviewModel.strings)
