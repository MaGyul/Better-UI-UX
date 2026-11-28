"""api_demo 의 소리·영상 맞춤 확인 영상(av-sync-test.mp4, av-sync-test.webm)을 FFmpeg 로 만든다. 글꼴·외부 그림 없이 상자와 사인파만 쓴다.

- 10초, 640x360, 30fps, 반복 재생하면 이어진다.
- 매 초 정각: 화면 전체가 2프레임(약 67ms) 하얗게 번쩍이고 같은 순간 1000Hz 삑(67ms). 5초마다(0초, 5초)는 노란 번쩍임과 1500Hz.
- 가운데 세로선: 움직이는 네모가 매 초 정각에 이 선을 지난다. 소리가 네모가 선에 닿을 때 나야 맞는 것이다.
- 위쪽 칸 10개: 지난 초를 센다(반복 위치).
- mp4(H.264 + AAC)는 FFmpeg 없이도 재생되고, webm(VP9 + Opus)은 FFmpeg 로만 재생된다: 두 해독기를 모두 확인할 수 있다.

실행: python art/media/make_sync_test.py  (PATH 에 ffmpeg 필요)
"""
import pathlib
import subprocess

W, H, FPS, DUR = 640, 360, 30, 10
FLASH = 2 / FPS                      # 번쩍임·삑 길이(2프레임)
here = pathlib.Path(__file__).resolve().parent

bg = [f"color=c=0x1A1C28:s={W}x{H}:r={FPS}:d={DUR}",
      f"drawbox=x={W // 2 - 1}:y=90:w=2:h=180:color=0x8090B0:t=fill"]                          # 맞출 선
for i in range(10):                                                                              # 지난 초 세기
    x = (W - 10 * 44) // 2 + i * 44
    bg.append(f"drawbox=x={x}:y=40:w=36:h=16:color=0x3A4060:t=fill")
    bg.append(f"drawbox=x={x}:y=40:w=36:h=16:color=0x8DB8FF:t=fill:enable='gte(t,{i})'")
top = [f"[bg][dot]overlay=x='{W // 2 - 10}+(mod(t+0.5,1)-0.5)*{W - 120}':y=170:eval=frame",   # 매 초 선을 지나는 네모(drawbox 의 x 는 t 를 쓰지 못한다)
       f"drawbox=x=0:y=0:w={W}:h={H}:color=white:t=fill:enable='lt(mod(t,1),{FLASH:.4f})*gte(mod(t,5),1)'",
       f"drawbox=x=0:y=0:w={W}:h={H}:color=0xFFD84A:t=fill:enable='lt(mod(t,5),{FLASH:.4f})'",
       "format=yuv420p"]
graph = ",".join(bg) + "[bg];" + f"color=c=0x4F8EF7:s=20x20:r={FPS}:d={DUR}[dot];" + ",".join(top)
a = (f"aevalsrc='0.6*sin(2*PI*if(lt(mod(t,5),1),1500,1000)*t)*lt(mod(t,1),{FLASH:.4f})'"
     f":s=44100:c=stereo:d={DUR}")

images = here.parent.parent / 'backend-mc26/src/main/resources/assets/better_uiux/images'
outputs = {
    # H.264 Constrained Baseline + AAC: FFmpeg 가 없어도(순수 Java 해독기) 재생된다
    'av-sync-test.mp4': ['-c:v', 'libx264', '-profile:v', 'baseline', '-preset', 'veryslow', '-crf', '28', '-g', str(FPS), '-pix_fmt', 'yuv420p',
                         '-c:a', 'aac', '-b:a', '96k', '-movflags', '+faststart'],
    # VP9 + Opus: FFmpeg 로만 재생된다(api_demo 의 webm 확인)
    'av-sync-test.webm': ['-c:v', 'libvpx-vp9', '-b:v', '0', '-crf', '40', '-g', str(FPS), '-pix_fmt', 'yuv420p', '-c:a', 'libopus', '-b:a', '64k'],
}
for name, codec in outputs.items():
    out = images / name
    subprocess.run(['ffmpeg', '-y', '-hide_banner', '-loglevel', 'error', '-f', 'lavfi', '-i', graph, '-f', 'lavfi', '-i', a,
                    *codec, '-t', str(DUR), str(out)], check=True)
    print('wrote', out, out.stat().st_size, 'bytes')
