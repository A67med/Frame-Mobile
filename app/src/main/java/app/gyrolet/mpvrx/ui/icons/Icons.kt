/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unified Lucide Icon System.
 * All interface icons use Lucide outlines for consistency, with matching filled
 * silhouettes in [FrameFilledVectors] for active/selected states.
 */

package app.gyrolet.mpvrx.ui.icons

import androidx.annotation.DrawableRes
import com.composables.icons.lucide.AlignCenter
import com.composables.icons.lucide.AlignJustify
import com.composables.icons.lucide.AlignLeft
import com.composables.icons.lucide.AlignRight
import com.composables.icons.lucide.AlignVerticalJustifyCenter
import com.composables.icons.lucide.Aperture
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowDownAZ
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.AudioWaveform
import com.composables.icons.lucide.BadgeCheck
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Blend
import com.composables.icons.lucide.Bold
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.Bug
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Captions
import com.composables.icons.lucide.ChartColumn
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.CircleMinus
import com.composables.icons.lucide.CirclePlay
import com.composables.icons.lucide.CirclePlus
import com.composables.icons.lucide.CircleUser
import com.composables.icons.lucide.CircleX
import com.composables.icons.lucide.Clapperboard
import com.composables.icons.lucide.Clipboard
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CloudDownload
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Code
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Contrast
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Crop
import com.composables.icons.lucide.Crown
import com.composables.icons.lucide.Dices
import com.composables.icons.lucide.DiscAlbum
import com.composables.icons.lucide.DollarSign
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Droplet
import com.composables.icons.lucide.Droplets
import com.composables.icons.lucide.Ear
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.FastForward
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.FilePlus
import com.composables.icons.lucide.FileQuestion
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.FileUp
import com.composables.icons.lucide.Files
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Fingerprint
import com.composables.icons.lucide.FlipHorizontal
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderArchive
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.FolderSearch
import com.composables.icons.lucide.FolderUp
import com.composables.icons.lucide.FolderX
import com.composables.icons.lucide.GalleryVerticalEnd
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.GitFork
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.GripHorizontal
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.HardDrive
import com.composables.icons.lucide.Headphones
import com.composables.icons.lucide.Heart
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Italic
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.LayoutList
import com.composables.icons.lucide.Link2
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.ListEnd
import com.composables.icons.lucide.ListFilter
import com.composables.icons.lucide.ListMusic
import com.composables.icons.lucide.ListPlus
import com.composables.icons.lucide.ListStart
import com.composables.icons.lucide.ListVideo
import com.composables.icons.lucide.ListX
import com.composables.icons.lucide.LocateFixed
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.MemoryStick
import com.composables.icons.lucide.MessageSquareQuote
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.MicVocal
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.MonitorPlay
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Network
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.PanelsTopLeft
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.PencilOff
import com.composables.icons.lucide.PictureInPicture2
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RemoveFormatting
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.Repeat1
import com.composables.icons.lucide.Rewind
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Scan
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SearchX
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.Shuffle
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.SlidersVertical
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sparkle
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Speaker
import com.composables.icons.lucide.SquarePlay
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.SunDim
import com.composables.icons.lucide.SunMedium
import com.composables.icons.lucide.Tag
import com.composables.icons.lucide.Thermometer
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Trophy
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.Unlink2
import com.composables.icons.lucide.Unplug
import com.composables.icons.lucide.Usb
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Video
import com.composables.icons.lucide.Volume
import com.composables.icons.lucide.Volume1
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.WandSparkles
import com.composables.icons.lucide.WifiOff
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Zap
import com.composables.icons.lucide.ZoomIn
import app.gyrolet.mpvrx.R as FrameR

@Suppress("MemberVisibilityCanBePrivate")
object Icons {
  /** Matching filled variants on the Lucide 24x24 grid for active navigation & toggle states. */
  object Filled {
    val Home by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.HouseFilled) }
    val Music by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.MusicFilled) }
    val Library by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.LibraryFilled) }
    val Radar by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.CompassFilled) }
    val Settings by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.SettingsFilled) }
    val Play by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.PlayFilled) }
    val Pause by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.PauseFilled) }
    val Favorite by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.HeartFilled) }
    val Star by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.StarFilled) }
    val Bookmark by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.BookmarkFilled) }
  }

  /** Primary unified Lucide outline icon catalog used application-wide. */
  object RoundedFilled {
    val AccessTime by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Clock) }
    val AccountCircle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CircleUser) }
    val AccountTree by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.GitFork) }
    val Add by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Plus) }
    val AddCircle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CirclePlus) }
    val AddToQueue by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListPlus) }
    val AlignVerticalCenter by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.AlignVerticalJustifyCenter) }
    val Article by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FileText) }
    val ArrowBack by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ArrowLeft, mirrorInRtl = true) }
    val ArrowDropDown by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronDown) }
    val ArrowForward by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ArrowRight, mirrorInRtl = true) }
    val AspectRatio by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Crop) }
    val Audiotrack by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Music) }
    val AutoAwesome by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sparkles) }
    val AutoFixHigh by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.WandSparkles) }
    val Aperture by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Aperture) }
    val AvTimer by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Timer) }
    val Block by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Ban) }
    val Bolt by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Zap) }
    val BlurOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Droplet) }
    val BlurOn by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Droplets) }
    val Bookmarks by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Bookmark) }
    val Bookmark by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.BookmarkFilled) }
    val BorderColor by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Pencil) }
    val BorderStyle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Scan) }
    val BrandFamily by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Layers) }
    val Brightness6 by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SunMedium) }
    val BrightnessHigh by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sun) }
    val BrightnessLow by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SunDim) }
    val BrightnessMedium by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SunMedium) }
    val BringYourOwnIp by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Network) }
    val BugReport by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Bug) }
    val CalendarToday by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Calendar) }
    val CameraAlt by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Camera) }
    val Cancel by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CircleX) }
    val Check by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Check) }
    val CheckCircle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CircleCheck) }
    val ChevronLeft by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronLeft, mirrorInRtl = true) }
    val ChevronRight by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronRight, mirrorInRtl = true) }
    val Clear by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.X) }
    val Close by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.X) }
    val CloudDownload by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CloudDownload) }
    val Code by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Code) }
    val ContentCut by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Scissors) }
    val ContentCopy by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Copy) }
    val ContentPaste by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Clipboard) }
    val CreateNewFolder by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderPlus) }
    val Crown by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Crown) }
    val Delete by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Trash2) }
    val DeveloperBoard by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Cpu) }
    val Download by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Download) }
    val DragHandle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.GripHorizontal) }
    val DriveFileMove by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderInput) }
    val DriveFileRenameOutline by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Pencil) }
    val DriveFolderUpload by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderUp) }
    val Edit by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Pencil) }
    val EditOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.PencilOff) }
    val Equalizer by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SlidersVertical) }
    val ErrorOutline by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CircleAlert) }
    val ExitToApp by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LogOut) }
    val Explore by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Compass) }
    val Key by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.KeyRound) }
    val ExpandLess by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronUp) }
    val ExpandMore by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronDown) }
    val FastForward by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FastForward) }
    val FastRewind by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Rewind) }
    val FileDownload by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FileDown) }
    val FileOpen by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FilePlus) }
    val FileUpload by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FileUp) }
    val FitScreen by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Maximize) }
    val Flip by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FlipHorizontal) }
    val Fingerprint by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Fingerprint) }
    val Folder by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Folder) }
    val FolderOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderX) }
    val FolderOpen by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderOpen) }
    val FolderZip by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderArchive) }
    val FormatAlignCenter by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.AlignCenter) }
    val FormatAlignJustify by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.AlignJustify) }
    val FormatAlignLeft by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.AlignLeft) }
    val FormatAlignRight by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.AlignRight) }
    val FormatBold by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Bold) }
    val FormatClear by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RemoveFormatting) }
    val FormatColorReset by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RemoveFormatting) }
    val FormatColorText by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Type) }
    val FormatItalic by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Italic) }
    val FormatSize by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Type) }
    val Gesture by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Hand) }
    val Gradient by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Blend) }
    val Grain by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sparkle) }
    val GridView by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LayoutGrid) }
    val Headset by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Headphones) }
    val HdrOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Contrast) }
    val HdrOn by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sun) }
    val History by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.History) }
    val NewReleases by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sparkles) }
    val Home by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.House) }
    val Info by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Info) }
    val Image by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Image) }
    val InsertDriveFile by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FileText) }
    val KeyboardArrowDown by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronDown) }
    val KeyboardArrowLeft by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronLeft, mirrorInRtl = true) }
    val KeyboardArrowRight by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronRight, mirrorInRtl = true) }
    val KeyboardArrowUp by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChevronUp) }
    val Language by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Globe) }
    val Link by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Link2) }
    val Translate by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Languages) }
    val LinkOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Unlink2) }
    val Lock by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Lock) }
    val LockOpen by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LockOpen) }
    val Lyrics by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.MessageSquareQuote) }
    val LocateCurrent by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LocateFixed) }
    val MediaOutput by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Speaker) }
    val Memory by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.MemoryStick) }
    val Mic by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Mic) }
    val Person by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.User) }
    val MonetizationOn by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.DollarSign) }
    val MoonStars by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Moon) }
    val MoreVert by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.EllipsisVertical) }
    val MenuBook by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.BookOpen) }
    val Movie by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Clapperboard) }
    val Mystery by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Search) }
    val Notifications by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Bell) }
    val NotInterested by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Ban) }
    val Opacity by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Droplet) }
    val Palette by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Palette) }
    val Pause by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.PauseFilled) }
    val PictureInPictureAlt by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.PictureInPicture2) }
    val PlayArrow by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.PlayFilled) }
    val SmartDisplay by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.MonitorPlay) }
    val Videocam by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Video) }
    val Visibility by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Eye) }
    val VisibilityOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.EyeOff) }
    val HelpOutline by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CircleHelp) }
    val PlaylistAdd by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListPlus) }
    val PlaylistRemove by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListX) }
    val PlaylistPlay by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListVideo) }
    val Subscriptions by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SquarePlay) }
    val PushPin by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Pin) }
    val QueueMusic by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListMusic) }
    val Refresh by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RefreshCw) }
    val Remove by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Minus) }
    val RemoveCircle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CircleMinus) }
    val Repeat by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Repeat) }
    val RepeatOn by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Repeat) }
    val RepeatOne by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Repeat1) }
    val ReplaceAudio by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.AudioWaveform) }
    val Replay by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RotateCcw) }
    val ResetIso by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RotateCcw) }
    val Restore by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Undo2) }
    val RotateLeft by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RotateCcw) }
    val RotateRight by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RotateCw) }
    val RoundedCorner by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Scan) }
    val ScreenRotation by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Smartphone) }
    val SdCard by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.HardDrive) }
    val Search by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Search) }
    val Settings by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Settings) }
    val Security by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Shield) }
    val Seerr by lazy(LazyThreadSafetyMode.NONE) { AppIcon(app.gyrolet.mpvrx.R.drawable.ic_seerr_logo) }
    val Shadow by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Layers) }
    val Share by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Share2) }
    val Shuffle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Shuffle) }
    val ShuffleOn by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Shuffle) }
    val SortByAlpha by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ArrowDownAZ) }
    val Star by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.StarFilled) }
    val Favorite by lazy(LazyThreadSafetyMode.NONE) { AppIcon(FrameFilledVectors.HeartFilled) }
    val FavoriteBorder by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Heart) }
    val Tv by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Tv) }
    val Trophy by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Trophy) }
    val Hd by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.MonitorPlay) }
    val SignalWifiStatusbarConnectedNoInternet4 by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.WifiOff) }
    val SkipNext by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SkipForward) }
    val SkipPrevious by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SkipBack) }
    val Slideshow by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SquarePlay) }
    val Speed by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Gauge) }
    val Subtitles by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Captions) }
    val SwapVert by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ArrowUpDown) }
    val SystemUpdate by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Download) }
    val Thermostat by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Thermometer) }
    val Timer by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Timer) }
    val Title by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Type) }
    val Tune by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SlidersHorizontal) }
    val Update by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.RefreshCw) }
    val Usb by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Usb) }
    val Verified by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.BadgeCheck) }
    val VideoLibrary by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Film) }
    val ViewList by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LayoutList) }
    val ViewModule by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LayoutGrid) }
    val Vignette by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Contrast) }
    val ViewQuilt by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.LayoutDashboard) }
    val VolumeDown by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Volume1) }
    val VolumeMute by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Volume) }
    val VolumeOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.VolumeX) }
    val VolumeUp by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Volume2) }
    val Warning by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.TriangleAlert) }
    val WbSunny by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sun) }
    val ZoomIn by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ZoomIn) }
    val ZoomOutMap by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Maximize2) }
    val PostProcessing by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Sparkles) }
    val MotionInterpolation by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.WandSparkles) }
    val FpsAuto by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Gauge) }
    val Fps24 by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Film) }
    val Fps30 by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Film) }
    val Fps60 by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Zap) }
    val Layers by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Layers) }
    val FilterList by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListFilter) }
    val Insights by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ChartColumn) }
    val Files by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Files) }
    val FileMissing by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FileQuestion) }
    val Album by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.DiscAlbum) }
    val Artist by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.MicVocal) }
    val Collections by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.GalleryVerticalEnd) }
    val Checklist by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListChecks) }
    val ArrowUp by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ArrowUp) }
    val ArrowDown by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ArrowDown) }
    val Dice by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Dices) }
    val CloudOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CloudOff) }
    val SearchOff by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.SearchX) }
    val Reorder by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.GripVertical) }
    val LayoutEdit by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.PanelsTopLeft) }
    val Label by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Tag) }
    val HearingImpaired by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Ear) }
    val Disconnected by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Unplug) }
    val PlayCircle by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.CirclePlay) }
    val PlayNext by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListStart) }
    val PlayLast by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.ListEnd) }
    val People by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Users) }
    val FolderSearch by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.FolderSearch) }
    val Hourglass by lazy(LazyThreadSafetyMode.NONE) { AppIcon(Lucide.Hourglass) }
  }

  object Alternatives {
    val AdvancedSettings get() = RoundedFilled.Code
  }

  /** Platform drawable resource IDs (Lucide-geometry XML vectors) for notifications, PiP, and widgets. */
  object Platform {
    @DrawableRes val FastRewind = FrameR.drawable.ic_frame_platform_rewind

    @DrawableRes val FastForward = FrameR.drawable.ic_frame_platform_fast_forward

    @DrawableRes val Replay10 = FrameR.drawable.ic_frame_platform_replay_10

    @DrawableRes val Forward10 = FrameR.drawable.ic_frame_platform_forward_10

    @DrawableRes val Previous = FrameR.drawable.ic_frame_platform_previous

    @DrawableRes val Play = FrameR.drawable.ic_frame_platform_play

    @DrawableRes val Pause = FrameR.drawable.ic_frame_platform_pause

    @DrawableRes val Next = FrameR.drawable.ic_frame_platform_next

    @DrawableRes val FavoriteBorder = FrameR.drawable.ic_frame_platform_favorite_border

    @DrawableRes val Favorite = FrameR.drawable.ic_frame_platform_favorite

    @DrawableRes val Repeat = FrameR.drawable.ic_frame_platform_repeat

    @DrawableRes val RepeatOn = FrameR.drawable.ic_frame_platform_repeat_on

    @DrawableRes val RepeatOne = FrameR.drawable.ic_frame_platform_repeat_one

    @DrawableRes val Stop = FrameR.drawable.ic_frame_platform_stop

    @DrawableRes val Close = FrameR.drawable.ic_frame_platform_close
  }
}
