import os

app = defines["app"]

format = "UDZO"
files = [app]
symlinks = {"Applications": "/Applications"}
background = defines["background"]

window_rect = ((200, 200), (660, 428))
default_view = "icon-view"
icon_size = 128
text_size = 13
icon_locations = {
    os.path.basename(app): (180, 180),
    "Applications": (480, 180),
}
