package feature.analytics.domain.util.backup

import core.presentation.UiText
import moneymanagerkmp.composeapp.generated.resources.Res
import moneymanagerkmp.composeapp.generated.resources.backup_error_csv_data_empty
import moneymanagerkmp.composeapp.generated.resources.backup_error_downloads_path_empty
import moneymanagerkmp.composeapp.generated.resources.backup_error_json_parse
import moneymanagerkmp.composeapp.generated.resources.backup_error_restore_exception
import moneymanagerkmp.composeapp.generated.resources.backup_error_save_failed

fun BackupError.toUiText(): UiText {
    return when (this) {
        BackupError.LocalError.DOWNLOADS_PATH_IS_EMPTY -> UiText.StringResourceId(Res.string.backup_error_downloads_path_empty)
        BackupError.LocalError.CSV_DATA_IE_EMPTY -> UiText.StringResourceId(Res.string.backup_error_csv_data_empty)
        BackupError.LocalError.RESTORE_EXCEPTION -> UiText.StringResourceId(Res.string.backup_error_restore_exception)
        BackupError.LocalError.JSON_DECODE_ERROR -> UiText.StringResourceId(Res.string.backup_error_json_parse)
        BackupError.LocalError.BACKUP_FAILED -> UiText.StringResourceId(Res.string.backup_error_save_failed)
    }
}
