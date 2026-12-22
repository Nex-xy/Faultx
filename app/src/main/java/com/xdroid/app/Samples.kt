package com.xdroid.app

object Samples {
    val all: LinkedHashMap<String, String> = linkedMapOf(
        "hello" to """print("Hello from X-Droid!")

for i in range(1, 6):
    print("Line", i)
""",
        "input_demo" to """name = input("Your name: ")
age = int(input("Your age: "))
print(f"Hi {name}, next year you will be {age + 1}!")
""",
        "android_toast" to """from xdroid import toast, vibrate, battery

toast("Hello from Python!")
vibrate(300)
print("Battery:", battery(), "%")
""",
        "device_info" to """from xdroid import device_info, workspace

print(device_info())
print("Workspace:", workspace())
""",
        "numpy_demo" to """import numpy as np

a = np.arange(12).reshape(3, 4)
print(a)
print("sum:", a.sum(), " mean:", a.mean())
print("transpose:")
print(a.T)
""",
        "image_pillow" to """from PIL import Image, ImageDraw

img = Image.new("RGB", (240, 240), (0, 0, 0))
d = ImageDraw.Draw(img)
d.line((40, 40, 200, 200), fill=(229, 9, 20), width=24)
d.line((200, 40, 40, 200), fill=(229, 9, 20), width=24)
img.save("x_logo.png")
print("Saved x_logo.png", img.size)
""",
        "http_request" to """import requests

r = requests.get("https://api.github.com", timeout=15)
print(r.status_code)
print(r.headers.get("content-type"))
""",
        "matplotlib_plot" to """import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

x = np.linspace(0, 10, 200)
plt.figure(figsize=(5, 3))
plt.plot(x, np.sin(x), color="red")
plt.title("X-Droid plot")
plt.savefig("plot.png", dpi=100)
print("Saved plot.png (tap it in Files to preview)")
""",
        "pandas_demo" to """import pandas as pd

df = pd.DataFrame({"name": ["A", "B", "C"], "score": [90, 75, 82]})
print(df)
print("mean:", df["score"].mean())
""",
        "opencv_demo" to """import cv2
import numpy as np

img = np.zeros((240, 240, 3), dtype=np.uint8)
cv2.line(img, (30, 30), (210, 210), (20, 9, 229), 20)
cv2.line(img, (210, 30), (30, 210), (20, 9, 229), 20)
cv2.imwrite("cv_x.png", img)
print("OpenCV", cv2.__version__, "- saved cv_x.png")
""",
        "sklearn_demo" to """from sklearn.linear_model import LinearRegression
import numpy as np

X = np.array([[1], [2], [3], [4]])
y = np.array([2, 4, 6, 8])
m = LinearRegression().fit(X, y)
print("predict 5 ->", m.predict([[5]])[0])
""",
        "turtle_art" to """import turtle

t = turtle.Turtle()
t.speed(0)
t.pensize(2)
for i in range(60):
    t.color("red" if i % 2 == 0 else "black")
    t.forward(i * 4)
    t.left(91)
turtle.done()
""",
        "pygame_touch" to """import pygame

pygame.init()
screen = pygame.display.set_mode((480, 800))
clock = pygame.time.Clock()
x, y = 240, 400
running = True
while running:
    for e in pygame.event.get():
        if e.type == pygame.QUIT:
            running = False
        elif e.type in (pygame.MOUSEBUTTONDOWN, pygame.MOUSEMOTION):
            x, y = e.pos
    screen.fill((0, 0, 0))
    pygame.draw.circle(screen, (229, 9, 20), (x, y), 40)
    pygame.display.flip()
    clock.tick(60)
pygame.quit()
""",
        "clipboard" to """from xdroid import clipboard_set, clipboard_get

clipboard_set("Copied by X-Droid")
print("Clipboard:", clipboard_get())
"""
    )
}
