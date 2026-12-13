"""In progress."""
from .palette import palette_for
BUILDERS = {}
def palette_of(name):
    return palette_for(name)
def animations_for(name, built):
    raise KeyError(name)
