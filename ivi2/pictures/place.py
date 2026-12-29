"""Where the 3D car and the raw renders are (GEM_WORK), and where the app keeps its pictures."""
import os
WORK = os.environ.get('GEM_WORK', os.path.expanduser('~/gem-pictures')).rstrip('/') + '/'
LOOK = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/assets/look')) + '/'
os.makedirs(WORK + 'shots', exist_ok=True)
