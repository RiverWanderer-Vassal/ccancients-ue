# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import sys,glob
from PIL import Image
fs=sorted(glob.glob(sys.argv[1]+'/fig_*.png'));N=len(fs);C=min(N,10)
im=Image.new('RGB',(C*130,((N+C-1)//C)*170),(170,160,110))
for i,f in enumerate(fs):
    o=Image.open(f);sc=min(120/o.width,150/o.height);o=o.resize((int(o.width*sc),int(o.height*sc)),Image.LANCZOS)
    im.paste(o,((i%C)*130+5,(i//C)*170+10),o)
im.save(sys.argv[2])
