import subprocess,sys,os
adb=os.path.join(os.path.dirname(__file__),"bin","platform-tools","adb.exe")
d=subprocess.run([adb,"-s",os.environ["TV_ADDR"],"exec-out","screencap","-p"],capture_output=True).stdout
i=d.find(b"\x89PNG"); open(sys.argv[1],"wb").write(d[i:]); print(len(d)-i)
