from flask import Flask
from auth.routes import auth_bp, refresh_bp
from profiles.routes import profiles_bp
from sessions.routes import sessions_bp
from devices.routes import devices_bp
from data.routes import data_bp
from auth.confing import SECRET_KEY
from sessions import init_app as init_sessions
from flask_jwt_extended import JWTManager
from sessions.config import JWT_SECRET_KEY

app = Flask(__name__)
app.config['SECRET_KEY'] = SECRET_KEY
# Set JWT configuration in the main app file
# Example of a random, secure JWT secret key for development (NOT recommended for production)
app.config["JWT_SECRET_KEY"] = JWT_SECRET_KEY
app.config["JWT_TOKEN_LOCATION"] = ["headers"]  # Token location in the Authorization header

# Initialize sessions-related setup
init_sessions(app)


jwt = JWTManager(app)  # Initialize JWT Manager with the Flask app


# Register blueprints once with appropriate URL prefixes
app.register_blueprint(auth_bp, url_prefix="/auth")
app.register_blueprint(refresh_bp, url_prefix="/auth")  # Refresh token routes
app.register_blueprint(profiles_bp, url_prefix="/profiles")
app.register_blueprint(data_bp, url_prefix="/data")
app.register_blueprint(devices_bp, url_prefix="/devices")

if __name__ == '__main__':
    app.run(debug=True)








