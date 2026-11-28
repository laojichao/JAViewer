# JAViewer

质感设计，更优雅的驾车体验。

## 官方 Telegram 交流群

点击加入 [JAViewer 官方步行街](https://t.me/joinchat/Bp7eL0ehwp4WI-GxWxitQg)（禁止车辆通行）。

## 变更内容

基于原版 2.0.0-Alpha-1 修改了指向地址，增加欧美区，并修复了其他 Bug。

> 由于签名不同，需要先卸载原版再安装，收藏不会丢。通常情况下无需手动修改 `properties.json`，即装即用。

**下载地址**：<https://github.com/SeanChengN/JAViewer/releases>

## 当前数据源

| 分类 | 地址 |
| --- | --- |
| AVMOO 日本 | <https://avmoo.shop> |
| AVSOX 日本无码 | <https://avsox.click> |
| AVMOO 欧美 | <https://avmemo.asia> |

## 已知问题

### Q1. 无法在线播放

原作者搭建的源 `api.rekonquer.com` 已失效，因此无法在线播放。

可考虑改用 Avgle API，但官方不允许嵌入式播放器，只能打开网页播放以保证其广告收入。

> 建议直接在 [Avgle](https://avgle.com/) 观看，打开 App 多此一举。

### Q2. 无法保存收藏

Android Q 的文件权限变更导致无法保存配置文件。

已修复。如果仍然无法保存，请卸载后重新安装，并再次授予存储权限。

### Q3. 界面白屏

可能是在线网站的网址变更，也可能是网络问题。

切换一次无码再切回有码，应用会自动更新网址。若仍未恢复，请检查网络环境（网站被墙，需要自备网络工具）。

### Q4. 卡在启动页

应用启动时会联网检查数据，如果无法获取配置就会卡在启动页。

必定与网络有关，请更换线路或网络工具，参考 [issues #9](https://github.com/SeanChengN/JAViewer/issues/9)。

### Q5. 无法打开旧收藏

在线网站的域名变更后，旧收藏里的链接不会同步更新。

用支持文本查找替换的应用（如 MT 管理器）打开 `properties.json`（通常位于根目录的 `JAViewer` 文件夹内），把旧域名全部替换为新域名并保存，然后重启应用。以后网址再变更时，按同样方式操作即可。

#### 域名变更记录

| 确认日期 | 旧域名 | 新域名 |
| --- | --- | --- |
| 2026-11-28 | avmoo.casa | avmoo.shop |
| 2026-11-28 | avsox.website | avsox.click |
| 2021-06-09 | avmoo.cyou | avmoo.casa |
| 2020-11-27 | avsox.cyou | avsox.website |
| 2020-11-27 | avmoo.host | avmoo.cyou |
| 2020-10-04 | avmoo.host | avmoo.site |
| 2020-08-24 | avsox.icu | avsox.cyou |
| 2020-08-12 | avsox.host | avsox.icu |
| 2020-04-16 | avmask.com | avmoo.host |
| 2020-01-26 | avsox.asia | avsox.host |
| 2019-09-19 | avmoo.asia | avmask.com |
