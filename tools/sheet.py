import sys
from PIL import Image
im=[Image.open(f"shots/{i}.png").convert("RGB") for i in sys.argv[1:]]; h=1100; im=[i.resize((i.width*h//i.height,h)) for i in im]
o=Image.new("RGB",(sum(i.width+8 for i in im),h)); x=0
for i in im: o.paste(i,(x,0)); x+=i.width+8
o.save("shots/sheet.png")
