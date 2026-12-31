#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Uma webcam de mentira para o Android virtual: a foto de teste do MediaPipe (Google), andando de um lado para o outro e se inclinando. Com 2, são duas pessoas lado
# a lado, a segunda espelhada, menor e em outro ritmo. A foto não fica no repositório nem no app
set -e
curl -fsSL -o pessoa.jpg https://storage.googleapis.com/mediapipe-assets/pose.jpg
if [ "$2" = 2 ]; then
  ffmpeg -v error -y -loop 1 -framerate 30 -t 8 -i pessoa.jpg -filter_complex "[0]scale=540:360,crop=320:340:110:20,split[a][b];[b]hflip,scale=300:-2[c];color=gray:s=640x480:r=30[f];[f][a]overlay=x='-5+20*sin(2*PI*t*0.75)':y='90+30*sin(2*PI*t*1)'[g];[g][c]overlay=x='340+18*sin(2*PI*t*0.5)':y='130+35*sin(2*PI*t*0.75)',format=yuyv422" -t 8 -c:v rawvideo pessoa.avi
else
  ffmpeg -v error -y -loop 1 -framerate 30 -t 8 -i pessoa.jpg -vf "scale=720:480,pad=960:480:120:0:gray,crop=640:480:x='160+90*sin(2*PI*t*0.75)':y=0,rotate='0.4*sin(2*PI*t/8)':c=gray,format=yuyv422" -c:v rawvideo pessoa.avi
fi
[ -n "$1" ] || exit 0
sudo udevadm settle || true; sudo chmod 666 "$1"; ls -l "$1"
nohup ffmpeg -v error -re -stream_loop -1 -i pessoa.avi -f v4l2 -pix_fmt yuyv422 "$1" > pessoa.log 2>&1 &
sleep 5; sudo chmod 666 "$1"; ls -l "$1"; cat pessoa.log
