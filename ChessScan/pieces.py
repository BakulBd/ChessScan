"""The board's vector pieces, in a 48-unit design grid. No font dependency."""
from pathlib import Path
import sys
out=Path(__file__).parent/'app/src/main/res/drawable'
p={
'p':('M 12,37 Q 12,32 18,29 L 19,25 C 10,19 15,9 24,9 C 33,9 38,19 29,25 L 30,29 Q 36,32 36,37 Z','M 18.5,26 H 29.5'),
'r':('M 11,8 H 17 V 13 H 21 V 8 H 27 V 13 H 31 V 8 H 37 V 17 L 33,21 L 33,32 L 36,36 V 38 H 12 V 36 L 15,32 V 21 L 11,17 Z','M 12,17 H 36 M 16,21 H 32 M 16,32 H 32'),
'b':('M 12,37 Q 12,33 17,31 L 18,27 Q 8,22 24,7 Q 40,22 30,27 L 31,31 Q 36,33 36,37 Z M 21,6 A 3,3 0 1,0 27,6 A 3,3 0 1,0 21,6 Z','M 29,13 L 23,20 M 18,27 H 30 M 17,31 H 31'),
'n':('M 10,38 C 10,31 20,28 22,20 L 13,26 Q 9,28 7,22 L 16,10 L 16,5 L 23,8 L 28,6 L 27,10 C 38,14 39,28 37,38 Z','M 26,14 Q 34,18 33,30 M 17,16 L 18,15 M 10,22 L 11,22'),
'q':('M 13,37 L 16,31 L 8,13 L 19,21 L 16,9 L 23,19 L 24,7 L 26,19 L 32,9 L 29,21 L 40,13 L 32,31 L 35,37 Z','M 15,29 Q 24,26 33,29 M 16,32 Q 24,30 32,32'),
'k':('M 12,37 L 15,31 C 4,19 11,12 19,17 Q 19,13 24,11 Q 29,13 29,17 C 37,12 44,19 33,31 L 36,37 Z','M 24,4 V 12 M 20,7 H 28 M 19,17 L 24,25 L 29,17 M 14,29 Q 24,26 34,29 M 15,32 Q 24,29 33,32')
}
def dot(x,y,r):
    return f'M {x-r},{y} a {r},{r} 0 1,0 {r*2},0 a {r},{r} 0 1,0 {-r*2},0 Z'
def gen(ch,b):
    fg='#FFFEF6' if not b else '#182631'
    outline='#13242C'
    stroke=outline if not b else '#E2EBE2'
    body,details=p[ch]
    arr=[(body,fg,outline,2)]
    if ch=='k':
        arr.append(('M 24,4 V 12 M 20,7 H 28','none',outline,2.7))
        details=details[details.index('M 19,17'):]
    arr.append((details,'none',stroke,1.9))
    if ch=='q':
        for x,y in [(8,13),(16,9),(24,6),(32,9),(40,13)]:arr.append((dot(x,y,2),fg,outline,1.6))
    arr.append(('M 11,37 H 37 Q 40,37 40,42 H 8 Q 8,37 11,37 Z',fg,outline,2))
    if b:arr.append(('M 13,37 H 35','none',stroke,1.6))
    return arr
def vector(file,arr,size=48,box=48):
    svg=f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{size}dp" android:height="{size}dp" android:viewportWidth="{box}" android:viewportHeight="{box}">\n'
    for d,f,s,w in arr:
        f='#00000000' if f=='none' else f
        svg+=f'    <path android:pathData="{d}" android:fillColor="{f}" android:strokeColor="{s}" android:strokeWidth="{w}" android:strokeLineCap="round" android:strokeLineJoin="round" />\n'
    (out/(file+'.xml')).write_text(svg+'</vector>\n')
for ch in p:
    for b in [False,True]:vector(('b' if b else 'w')+ch,gen(ch,b))
vector('logo',[('M0,0 H48 V48 H0 Z','#60E5B4','#60E5B4',0)]+gen('n',True))
vector('status',[('M 10,38 C 10,31 20,28 22,20 L 13,26 Q 9,28 7,22 L 16,10 L 16,5 L 23,8 L 28,6 L 27,10 C 38,14 39,28 37,38 Z M8,40 H40 V44 H8 Z','#FFFFFF','#FFFFFF',1)])
vector('focus',[('M 9,3 H 5 Q 3,3 3,5 V9 M 15,3 H19 Q21,3 21,5 V9 M3,15 V19 Q3,21 5,21 H9 M15,21 H19 Q21,21 21,19 V15 M8,12 H16 M12,8 V16','none','#0D2825',2)],23,24)
