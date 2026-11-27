# Copies the page scripts out of Scripts.kt, so the desktop-browser checks run the very same text as the app.
import re, os
here = os.path.dirname(os.path.abspath(__file__))
s = open(os.path.join(here, '../app/src/main/java/io/github/dakingeman/browserlab/Scripts.kt')).read()
for k in ['FIND', 'FIND_SIDE', 'TRACK', 'INNER_SCROLL', 'FOCUS_SLIDER', 'PAGE_SIZE', 'LATCH', 'INNER_VEL']:
    m = re.search(r'const val ' + k + r' = """(.*?)"""', s, re.S); assert m, k
    open(os.path.join(here, k.lower() + '.js'), 'w').write(m.group(1))
print('scripts extracted')
