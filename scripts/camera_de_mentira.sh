#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Uma webcam de mentira para o Android virtual: a foto de teste do MediaPipe (Google), andando de um lado para o outro e se inclinando. A foto não fica no repositório nem no app
set -e
curl -fsSL -o pessoa.jpg https://storage.googleapis.com/mediapipe-assets/pose.jpg
ffmpeg -v error -y -loop 1 -framerate 30 -t 8 -i pessoa.jpg -vf "scale=720:480,pad=960:480:120:0:gray,crop=640:480:x='160+90*sin(2*PI*t*0.75)':y=0,rotate='0.4*sin(2*PI*t/8)':c=gray,format=yuyv422" -c:v rawvideo pessoa.avi
sudo udevadm settle || true; sudo chmod 666 "$1"; ls -l "$1"
nohup ffmpeg -v error -re -stream_loop -1 -i pessoa.avi -f v4l2 -pix_fmt yuyv422 "$1" > pessoa.log 2>&1 &
sleep 5; sudo chmod 666 "$1"; ls -l "$1"; cat pessoa.log
