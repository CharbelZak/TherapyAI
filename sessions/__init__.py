from flask import Blueprint
from .routes import sessions_bp
# Import routes so they get registered with the Blueprint
#from . import routes


# Register routes to this blueprint
def init_app(app):
    app.register_blueprint(sessions_bp, url_prefix="/sessions")
